package app.yoinks

import android.net.Uri
import yoinks.core.DetectedPlatform
import yoinks.core.DownloadChoice
import yoinks.core.DownloadProgress
import yoinks.core.MediaInfo

enum class AnalyzeStatus { PREPARING, UPDATING, FETCHING }

/** What the Downloading screen says under the progress bar. */
enum class DownloadStage { STARTING, REFRESHING, DOWNLOADING, PROCESSING, SAVING }

sealed interface UiState {
    data object Idle : UiState

    data class Analyzing(
        val url: String,
        val platform: DetectedPlatform,
        val status: AnalyzeStatus,
    ) : UiState

    data class ChoosingFormat(
        val url: String,
        val platform: DetectedPlatform,
        val info: MediaInfo,
        val choices: List<DownloadChoice>,
    ) : UiState

    data class Downloading(
        val source: ChoosingFormat,
        val choice: DownloadChoice,
        val progress: DownloadProgress,
        val stage: DownloadStage,
    ) : UiState

    data class Done(val uri: Uri, val name: String, val mimeType: String) : UiState

    /** [message] is yt-dlp's cleaned error, or null for a generic one. */
    data class Error(val message: String?) : UiState
}

sealed interface UiMessage {
    data object NoLinkFound : UiMessage
    data object Busy : UiMessage
    data object Updating : UiMessage
    data class Updated(val version: String) : UiMessage
    data class UpToDate(val version: String) : UiMessage
    data object UpdateFailed : UiMessage
}
