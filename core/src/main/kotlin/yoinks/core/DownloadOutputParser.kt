package yoinks.core

private const val PROGRESS_MARKER = "YOINK|"

/** Passed to yt-dlp with `--progress-template`. */
const val PROGRESS_TEMPLATE =
    "download:YOINK|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|" +
        "%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s"

enum class DownloadPhase { STARTING, DOWNLOADING, PROCESSING }

data class DownloadProgress(
    val downloadedBytes: Long = 0,
    val totalBytes: Long? = null,
    val speedBytesPerSecond: Double? = null,
    val etaSeconds: Long? = null,
    val part: Int = 1,
    val partCount: Int = 1,
    val phase: DownloadPhase = DownloadPhase.STARTING,
) {
    val fraction: Float?
        get() = totalBytes?.takeIf { it > 0 }
            ?.let { (downloadedBytes.toDouble() / it).coerceIn(0.0, 1.0).toFloat() }
}

/**
 * Reads yt-dlp's stdout line by line (run with `--newline --no-quiet`, [PROGRESS_TEMPLATE]
 * and `--print after_move:filepath`).
 */
class DownloadOutputParser {
    var progress: DownloadProgress = DownloadProgress()
        private set

    /** Absolute path of the finished file, printed by `--print after_move:filepath`. */
    var finalPath: String? = null
        private set

    private val destinationSet = linkedSetOf<String>()
    val destinations: Set<String> get() = destinationSet

    private var lastDownloaded = -1L

    /** Returns true if [progress] or [finalPath] changed. */
    fun feed(rawLine: String): Boolean {
        val line = rawLine.trim()
        if (line.isEmpty()) return false

        val marker = line.indexOf(PROGRESS_MARKER)
        if (marker >= 0) return parseProgress(line.substring(marker + PROGRESS_MARKER.length))

        FORMATS_REGEX.find(line)?.let { match ->
            val parts = match.groupValues[1].split('+').count { it.isNotBlank() }.coerceAtLeast(1)
            progress = progress.copy(partCount = maxOf(parts, progress.part))
            return true
        }

        DESTINATION_REGEX.find(line)?.let { destinationSet += it.groupValues[1].trim() }
        MERGER_REGEX.find(line)?.let { destinationSet += it.groupValues[1] }

        if (PROCESSING_PREFIXES.any { line.startsWith(it) }) {
            if (progress.phase == DownloadPhase.PROCESSING) return false
            progress = progress.copy(phase = DownloadPhase.PROCESSING, speedBytesPerSecond = null, etaSeconds = null)
            return true
        }

        if (line.startsWith("/")) {
            finalPath = line
            return true
        }
        return false
    }

    /** Files to delete when a download is cancelled. */
    fun cleanupPaths(): List<String> =
        (destinationSet.flatMap { listOf(it, "$it.part", "$it.ytdl") } + listOfNotNull(finalPath)).distinct()

    private fun parseProgress(rest: String): Boolean {
        val fields = rest.split('|')
        if (fields.size < 5) return false
        val downloaded = fields[0].toNonNegativeLong() ?: return false
        val total = fields[1].toNonNegativeLong()?.takeIf { it > 0 }
            ?: fields[2].toNonNegativeLong()?.takeIf { it > 0 }
        val speed = fields[3].trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
        val eta = fields[4].toNonNegativeLong()

        var part = progress.part
        if (lastDownloaded >= 0 && downloaded < lastDownloaded) part++
        lastDownloaded = downloaded

        progress = progress.copy(
            downloadedBytes = downloaded,
            totalBytes = total,
            speedBytesPerSecond = speed,
            etaSeconds = eta,
            part = part,
            partCount = maxOf(progress.partCount, part),
            phase = DownloadPhase.DOWNLOADING,
        )
        return true
    }

    private fun String.toNonNegativeLong(): Long? =
        trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }?.toLong()

    private companion object {
        val FORMATS_REGEX = Regex("""Downloading \d+ format\(s\): (\S+)""")
        val DESTINATION_REGEX =
            Regex("""^\[(?:download|ExtractAudio|VideoConvertor|VideoRemuxer)] Destination: (.+)$""")
        val MERGER_REGEX = Regex("""^\[Merger] Merging formats into "(.+)"$""")
        val PROCESSING_PREFIXES = listOf("[Merger]", "[ExtractAudio]", "[VideoConvertor]", "[VideoRemuxer]", "[Fixup")
    }
}

private val EXTRACTOR_PREFIX = Regex("""^\[[^\]]+]\s*""")

/** Last "ERROR:" line, without "ERROR:" and the "[extractor]" tag. */
fun cleanYtDlpError(output: String?): String? {
    if (output.isNullOrBlank()) return null
    val lines = output.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val error = lines.lastOrNull { it.startsWith("ERROR:") }
        ?: return lines.lastOrNull()
    return error.removePrefix("ERROR:").trim().replace(EXTRACTOR_PREFIX, "").trim().ifEmpty { null }
}
