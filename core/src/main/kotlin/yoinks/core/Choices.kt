package yoinks.core

enum class ChoiceKind { VIDEO, AUDIO }

/**
 * A downloadable option. The UI decides how to present it: [resolution] is null for
 * "best available" video and for audio.
 */
data class DownloadChoice(
    val kind: ChoiceKind,
    val height: Int?,
    /** Output container shown to the user, e.g. "MP4" or "MP3". */
    val format: String,
    val estimatedBytes: Long?,
    /** yt-dlp arguments that select and post-process this option. */
    val args: List<String>,
) {
    val id: String
        get() = when {
            kind == ChoiceKind.AUDIO -> "audio-mp3"
            height != null -> "video-$height"
            else -> "video-best"
        }

    val resolution: String? get() = height?.let { "${it}p" }
}

const val MAX_VIDEO_CHOICES = 8

internal fun videoScore(f: MediaFormat): Double =
    (f.tbr ?: 0.0) +
        (if (f.ext == "mp4") 10_000.0 else 0.0) +
        (if (f.vcodec?.startsWith("avc") == true) 5_000.0 else 0.0)

fun videoArgs(height: Int): List<String> = listOf(
    "-f", "bv*[height=$height]+ba/b[height=$height]/bv*[height<=$height]+ba/b",
    "--merge-output-format", "mp4",
)

val BEST_VIDEO_ARGS: List<String> = listOf("-f", "bv*+ba/b", "--merge-output-format", "mp4")

val MP3_ARGS: List<String> = listOf(
    "-f", "ba/b", "-x", "--audio-format", "mp3", "--audio-quality", "0",
)

fun buildChoices(info: MediaInfo): List<DownloadChoice> {
    val bestAudio = info.formats
        .filter { it.isAudioOnly }
        .maxByOrNull { it.abr ?: it.tbr ?: 0.0 }

    val choices = info.formats
        .filter { it.isVideo }
        .groupBy { it.height!! }
        .entries
        .sortedByDescending { it.key }
        .take(MAX_VIDEO_CHOICES)
        .map { (height, formats) ->
            val best = formats.maxBy(::videoScore)
            val size = best.size?.let { videoSize ->
                if (best.hasAudio) videoSize else videoSize + (bestAudio?.size ?: 0L)
            }
            DownloadChoice(ChoiceKind.VIDEO, height, "MP4", size, videoArgs(height))
        }
        .toMutableList()

    val onlyAudio = info.formats.isNotEmpty() && info.formats.all { it.isAudioOnly }
    if (choices.isEmpty() && !onlyAudio) {
        choices += DownloadChoice(ChoiceKind.VIDEO, null, "MP4", null, BEST_VIDEO_ARGS)
    }
    choices += DownloadChoice(ChoiceKind.AUDIO, null, "MP3", bestAudio?.size, MP3_ARGS)
    return choices
}
