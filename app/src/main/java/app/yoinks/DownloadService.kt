package app.yoinks

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import yoinks.core.formatEta
import yoinks.core.formatSpeed

/**
 * Keeps the process alive while [YoinksController] downloads, mirrors its state in a
 * progress notification and posts the result when it finishes.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller get() = yoinks
    private var observer: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var sawDownload = false
    private var lastNotifyAt = 0L
    private var lastStage: DownloadStage? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground(progressNotification(controller.state.value as? UiState.Downloading))
        if (intent?.action == ACTION_CANCEL) controller.cancel()
        if (observer == null) {
            acquireWakeLock()
            observer = scope.launch { controller.state.collect(::onState) }
        }
        return START_NOT_STICKY
    }

    private fun onState(state: UiState) {
        when (state) {
            is UiState.Downloading -> {
                sawDownload = true
                val now = SystemClock.elapsedRealtime()
                if (state.stage != lastStage || now - lastNotifyAt >= NOTIFY_INTERVAL_MS) {
                    lastStage = state.stage
                    lastNotifyAt = now
                    notifySafely(NOTIFICATION_PROGRESS, progressNotification(state))
                }
            }
            is UiState.Done -> {
                if (sawDownload) notifySafely(NOTIFICATION_RESULT, doneNotification(state))
                finish()
            }
            is UiState.Error -> {
                if (sawDownload) notifySafely(NOTIFICATION_RESULT, errorNotification(state))
                finish()
            }
            else -> finish()
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ limits dataSync services to 6 hours a day.
        controller.cancel()
        finish()
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun finish() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startInForeground(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIFICATION_PROGRESS, notification, type)
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yoinks:download").apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun progressNotification(state: UiState.Downloading?): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_yoinks)
            .setContentTitle(state?.source?.info?.title ?: state?.source?.url ?: getString(R.string.dl_starting))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.cancel), cancelIntent())

        val progress = state?.progress
        val fraction = progress?.fraction
        if (state?.stage == DownloadStage.DOWNLOADING && progress != null && fraction != null) {
            val percent = (fraction * 100).toInt()
            builder.setProgress(100, percent, false)
            builder.setContentText(
                listOfNotNull(
                    getString(R.string.dl_percent, percent),
                    progress.speedBytesPerSecond?.let(::formatSpeed),
                    progress.etaSeconds?.let { getString(R.string.dl_eta, formatEta(it)) },
                ).joinToString(" · "),
            )
            if (progress.partCount > 1) builder.setSubText(getString(R.string.dl_part, progress.part, progress.partCount))
        } else {
            builder.setProgress(0, 0, true)
            builder.setContentText(getString(stageText(state?.stage ?: DownloadStage.STARTING)))
        }
        return builder.build()
    }

    private fun doneNotification(state: UiState.Done): Notification {
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(state.uri, state.mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = PendingIntent.getActivity(
            this, state.uri.hashCode(), view,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_stat_yoinks)
            .setContentTitle(getString(R.string.notif_done))
            .setContentText(state.name)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
    }

    private fun errorNotification(state: UiState.Error): Notification {
        val text = state.message ?: getString(R.string.error_generic)
        return NotificationCompat.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_stat_yoinks)
            .setContentTitle(getString(R.string.notif_error))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun cancelIntent(): PendingIntent = PendingIntent.getService(
        this, 1,
        Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @SuppressLint("MissingPermission")
    private fun notifySafely(id: Int, notification: Notification) {
        val nm = NotificationManagerCompat.from(this)
        if (!nm.areNotificationsEnabled()) return
        try {
            nm.notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }

    private fun createChannels() {
        val nm = NotificationManagerCompat.from(this)
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_PROGRESS, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(getString(R.string.notif_channel_progress))
                .setShowBadge(false)
                .build(),
        )
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_RESULT, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(getString(R.string.notif_channel_result))
                .build(),
        )
    }

    companion object {
        private const val ACTION_CANCEL = "app.yoinks.action.CANCEL"
        private const val CHANNEL_PROGRESS = "downloads"
        private const val CHANNEL_RESULT = "results"
        private const val NOTIFICATION_PROGRESS = 1
        private const val NOTIFICATION_RESULT = 2
        private const val NOTIFY_INTERVAL_MS = 700L
        private const val WAKE_LOCK_TIMEOUT_MS = 6 * 60 * 60 * 1000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }

        fun stageText(stage: DownloadStage): Int = when (stage) {
            DownloadStage.STARTING -> R.string.dl_starting
            DownloadStage.REFRESHING -> R.string.dl_refreshing
            DownloadStage.DOWNLOADING -> R.string.dl_downloading
            DownloadStage.PROCESSING -> R.string.dl_processing
            DownloadStage.SAVING -> R.string.dl_saving
        }
    }
}
