package yoinks.core

import java.util.Locale
import kotlin.math.roundToLong

private val BYTE_UNITS = listOf("KB", "MB", "GB", "TB")

/** "512 B", "9.5 MB", "51 MB": one decimal below 10, none above. */
fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "${bytes.coerceAtLeast(0)} B"
    var value = bytes / 1024.0
    var unit = 0
    while (value >= 1024 && unit < BYTE_UNITS.lastIndex) {
        value /= 1024
        unit++
    }
    return if (value >= 10) {
        "${value.roundToLong()} ${BYTE_UNITS[unit]}"
    } else {
        String.format(Locale.US, "%.1f %s", value, BYTE_UNITS[unit])
    }
}

/** "2.0 MB/s" */
fun formatSpeed(bytesPerSecond: Double): String = formatBytes(bytesPerSecond.toLong()) + "/s"

/** "3:32", "1:02:03" */
fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val hours = s / 3600
    val minutes = (s % 3600) / 60
    val seconds = s % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatDuration(seconds: Double): String = formatDuration(seconds.roundToLong())

/** Remaining time, same shape as a duration: "0:45", "12:03". */
fun formatEta(seconds: Long): String = formatDuration(seconds)
