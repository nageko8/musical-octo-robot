package yoinks.core

/** One entry of the `formats` array in yt-dlp's JSON output. */
data class MediaFormat(
    val formatId: String,
    val ext: String? = null,
    val height: Int? = null,
    val vcodec: String? = null,
    val acodec: String? = null,
    val tbr: Double? = null,
    val abr: Double? = null,
    val filesize: Long? = null,
    val filesizeApprox: Long? = null,
) {
    /** Has a video stream with a known height (storyboards have vcodec "none"). */
    val isVideo: Boolean get() = vcodec != "none" && (height ?: 0) > 0 && ext != "mhtml"

    val isAudioOnly: Boolean get() = vcodec == "none" && acodec != "none" && ext != "mhtml"

    /** False only when yt-dlp explicitly says there is no audio. */
    val hasAudio: Boolean get() = acodec != "none"

    val size: Long? get() = filesize ?: filesizeApprox
}

/** The parts of yt-dlp's `-J` output the app cares about. */
data class MediaInfo(
    val id: String? = null,
    val title: String? = null,
    val uploader: String? = null,
    val durationSeconds: Double? = null,
    val thumbnail: String? = null,
    val webpageUrl: String? = null,
    val extractor: String? = null,
    val formats: List<MediaFormat> = emptyList(),
)
