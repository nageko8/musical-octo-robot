package app.yoinks

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import yoinks.core.MediaInfo
import yoinks.core.PROGRESS_TEMPLATE
import java.io.File
import java.io.IOException

class Probe(val url: String, val info: MediaInfo, val infoJson: File)

class YtDlpEngine(private val context: Context, private val prefs: Prefs) {
    enum class Status { PREPARING, UPDATING }

    private val initMutex = Mutex()
    private val updateMutex = Mutex()

    @Volatile
    private var initialized = false

    private val _version = MutableStateFlow<String?>(null)
    val version: StateFlow<String?> = _version.asStateFlow()

    private val ytdl get() = YoutubeDL.getInstance()

    suspend fun ensureInitialized() {
        if (initialized) return
        initMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                ytdl.init(context)
                FFmpeg.getInstance().init(context)
                _version.value = ytdl.version(context)
            }
            initialized = true
        }
    }

    /** Initializes and, at most once a day, updates yt-dlp, reporting what it is doing. */
    suspend fun prepare(onStatus: (Status) -> Unit) {
        if (!initialized) onStatus(Status.PREPARING)
        ensureInitialized()
        if (isUpdateDue() || updateMutex.isLocked) {
            onStatus(Status.UPDATING)
            updateIfDue()
        }
    }

    /** Never throws: on failure the next attempt is scheduled an hour later. */
    suspend fun updateIfDue() {
        ensureInitialized()
        updateMutex.withLock {
            if (!isUpdateDue()) return
            runCatching { update() }
        }
    }

    suspend fun forceUpdate(): YoutubeDL.UpdateStatus? {
        ensureInitialized()
        return updateMutex.withLock { update() }
    }

    private suspend fun update(): YoutubeDL.UpdateStatus? = try {
        val status = runInterruptible(Dispatchers.IO) {
            ytdl.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
        }
        prefs.nextUpdateCheckAt = System.currentTimeMillis() + DAY_MS
        _version.value = ytdl.version(context)
        status
    } catch (e: Exception) {
        prefs.nextUpdateCheckAt = System.currentTimeMillis() + HOUR_MS
        throw e
    }

    private fun isUpdateDue() = System.currentTimeMillis() >= prefs.nextUpdateCheckAt

    suspend fun probe(url: String, processId: String): Probe {
        ensureInitialized()
        val request = YoutubeDLRequest(url).apply {
            addOption("-J")
            addOption("--no-playlist")
            addOption("--no-warnings")
        }
        val response = runInterruptible(Dispatchers.IO) { ytdl.execute(request, processId, null) }
        return withContext(Dispatchers.IO) {
            val out = response.out
            val start = out.indexOf('{')
            if (start < 0) throw IOException(cleanOrNull(response.err))
            val json = MediaInfoJson.firstEntry(JSONObject(out.substring(start)))
                ?: throw IOException(cleanOrNull(response.err))
            val file = File(context.cacheDir, "info/$processId.json")
            file.parentFile?.mkdirs()
            file.writeText(json.toString())
            Probe(url, MediaInfoJson.parse(json), file)
        }
    }

    /**
     * Downloads into [workDir]. With [infoJson] the cached probe is reused (--load-info-json),
     * otherwise yt-dlp extracts [url] again. Every stdout line goes to [onLine].
     */
    suspend fun download(
        url: String,
        infoJson: File?,
        args: List<String>,
        workDir: File,
        processId: String,
        onLine: (String) -> Unit,
    ) {
        ensureInitialized()
        val request = if (infoJson != null) {
            YoutubeDLRequest(emptyList()).addCommands(listOf("--load-info-json", infoJson.absolutePath))
        } else {
            YoutubeDLRequest(url)
        }
        request.addCommands(args)
        request.addCommands(
            listOf(
                "--no-playlist",
                "--windows-filenames",
                "--newline", "--no-quiet", "--progress",
                "--progress-template", PROGRESS_TEMPLATE,
                "--print", "after_move:filepath", "--no-simulate",
                "--no-mtime",
                "-o", "${workDir.absolutePath}/%(title).60s.%(ext)s",
            ),
        )
        runInterruptible(Dispatchers.IO) {
            ytdl.execute(request, processId) { _, _, line -> onLine(line) }
        }
    }

    fun cancel(processId: String) {
        try {
            ytdl.destroyProcessById(processId)
        } catch (_: Exception) {
            // Already finished.
        }
    }

    private fun cleanOrNull(err: String?) = yoinks.core.cleanYtDlpError(err)

    private companion object {
        const val HOUR_MS = 60 * 60 * 1000L
        const val DAY_MS = 24 * HOUR_MS
    }
}
