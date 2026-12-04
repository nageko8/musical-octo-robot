package app.yoinks

import android.app.Application
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yoinks.core.DownloadChoice
import yoinks.core.DownloadOutputParser
import yoinks.core.DownloadPhase
import yoinks.core.DownloadProgress
import yoinks.core.buildChoices
import yoinks.core.cleanYtDlpError
import yoinks.core.detectPlatform
import yoinks.core.extractUrl
import java.io.File
import java.util.UUID

/** Single source of truth for the app, owned by [YoinksApplication]. */
class YoinksController(
    private val app: Application,
    val engine: YtDlpEngine,
    val prefs: Prefs,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<UiState>(UiState.Idle)
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    private var job: Job? = null
    private var processId: String? = null
    private var lastProbe: Probe? = null
    private var retryAction: (() -> Unit)? = null

    fun warmUp() {
        scope.launch {
            try {
                engine.ensureInitialized()
                engine.updateIfDue()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Retried on the next analysis.
            }
        }
    }

    fun message(message: UiMessage) {
        _messages.tryEmit(message)
    }

    fun submit(text: String) {
        if (_state.value is UiState.Downloading) {
            message(UiMessage.Busy)
            return
        }
        val url = extractUrl(text) ?: run {
            message(UiMessage.NoLinkFound)
            return
        }
        cancelJob()
        prefs.addHistory(url)
        retryAction = { submit(url) }
        val platform = detectPlatform(url)
        _state.value = UiState.Analyzing(url, platform, AnalyzeStatus.PREPARING)
        val pid = newProcessId()
        job = scope.launch {
            try {
                engine.prepare { status ->
                    val s = if (status == YtDlpEngine.Status.UPDATING) AnalyzeStatus.UPDATING else AnalyzeStatus.PREPARING
                    updateAnalyzing { it.copy(status = s) }
                }
                updateAnalyzing { it.copy(status = AnalyzeStatus.FETCHING) }
                val probe = engine.probe(url, pid)
                lastProbe = probe
                _state.value = UiState.ChoosingFormat(url, platform, probe.info, buildChoices(probe.info))
            } catch (e: Throwable) {
                handleFailure(e)
            }
        }
    }

    fun choose(choice: DownloadChoice) {
        val source = _state.value as? UiState.ChoosingFormat ?: return
        startDownload(source, choice)
    }

    private fun startDownload(source: UiState.ChoosingFormat, choice: DownloadChoice) {
        cancelJob()
        retryAction = { startDownload(source, choice) }
        val pid = newProcessId()
        val workDir = File(app.getExternalFilesDir(null) ?: app.filesDir, "work/$pid").apply { mkdirs() }
        _state.value = UiState.Downloading(source, choice, DownloadProgress(), DownloadStage.STARTING)
        DownloadService.start(app)

        job = scope.launch {
            var parser = DownloadOutputParser()
            val onLine: (String) -> Unit = { line ->
                if (parser.feed(line)) {
                    val progress = parser.progress
                    updateDownloading { s ->
                        val stage = when (progress.phase) {
                            DownloadPhase.PROCESSING -> DownloadStage.PROCESSING
                            DownloadPhase.DOWNLOADING -> DownloadStage.DOWNLOADING
                            DownloadPhase.STARTING -> s.stage
                        }
                        s.copy(progress = progress, stage = stage)
                    }
                }
            }
            try {
                val infoJson = lastProbe?.takeIf { it.url == source.url }?.infoJson?.takeIf { it.exists() }
                try {
                    engine.download(source.url, infoJson, choice.args, workDir, pid, onLine)
                } catch (e: YoutubeDLException) {
                    // Cached media URLs expire: retry once with a fresh extraction.
                    if (infoJson == null) throw e
                    ensureActive()
                    deletePaths(parser)
                    workDir.listFiles()?.forEach { it.deleteRecursively() }
                    parser = DownloadOutputParser()
                    updateDownloading { it.copy(progress = DownloadProgress(), stage = DownloadStage.REFRESHING) }
                    engine.download(source.url, null, choice.args, workDir, pid, onLine)
                }

                updateDownloading { it.copy(stage = DownloadStage.SAVING) }
                val output = parser.finalPath?.let(::File)?.takeIf { it.isFile } ?: findOutput(workDir)
                    ?: throw IllegalStateException("yt-dlp produced no file")
                val saved = Saver.save(app, output)
                _state.value = UiState.Done(saved.uri, saved.name, saved.mimeType)
            } catch (e: Throwable) {
                if (e is CancellationException || e is YoutubeDL.CanceledException) {
                    withContext(NonCancellable + Dispatchers.IO) { deletePaths(parser) }
                }
                handleFailure(e)
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { workDir.deleteRecursively() }
            }
        }
    }

    /** "Cancelar": analyzing goes home, downloading goes back to the format list. */
    fun cancel() {
        when (val s = _state.value) {
            is UiState.Analyzing -> {
                cancelJob()
                _state.value = UiState.Idle
            }
            is UiState.Downloading -> {
                cancelJob()
                _state.value = s.source
            }
            else -> Unit
        }
    }

    /** System back: cancel what is running, otherwise go home. */
    fun back() {
        when (_state.value) {
            is UiState.Analyzing, is UiState.Downloading -> cancel()
            else -> reset()
        }
    }

    fun reset() {
        if (_state.value is UiState.Downloading) return
        cancelJob()
        _state.value = UiState.Idle
    }

    fun retry() {
        retryAction?.invoke() ?: reset()
    }

    fun updateYtDlp() {
        val s = _state.value
        if (s is UiState.Analyzing || s is UiState.Downloading) {
            message(UiMessage.Busy)
            return
        }
        scope.launch {
            message(UiMessage.Updating)
            try {
                val status = engine.forceUpdate()
                val version = engine.version.value ?: "?"
                message(
                    if (status == YoutubeDL.UpdateStatus.DONE) UiMessage.Updated(version) else UiMessage.UpToDate(version),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(UiMessage.UpdateFailed)
            }
        }
    }

    private fun handleFailure(e: Throwable) {
        if (e is CancellationException) throw e
        // Process destroyed via cancel(): the state was already changed there.
        if (e is YoutubeDL.CanceledException) return
        _state.value = UiState.Error(
            when (e) {
                is YoutubeDLException -> cleanYtDlpError(e.message)
                is IllegalStateException -> null
                else -> e.message
            },
        )
    }

    private fun cancelJob() {
        processId?.let(engine::cancel)
        processId = null
        job?.cancel()
        job = null
    }

    private fun newProcessId(): String = UUID.randomUUID().toString().also { processId = it }

    private fun updateAnalyzing(change: (UiState.Analyzing) -> UiState.Analyzing) {
        _state.update { if (it is UiState.Analyzing) change(it) else it }
    }

    private fun updateDownloading(change: (UiState.Downloading) -> UiState.Downloading) {
        _state.update { if (it is UiState.Downloading) change(it) else it }
    }

    private fun deletePaths(parser: DownloadOutputParser) {
        parser.cleanupPaths().forEach { File(it).delete() }
    }

    private fun findOutput(workDir: File): File? =
        workDir.walkTopDown()
            .filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && !it.name.endsWith(".json") }
            .maxByOrNull { it.length() }
}
