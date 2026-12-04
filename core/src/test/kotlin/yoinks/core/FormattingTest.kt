package yoinks.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {
    private val mb = 1024L * 1024

    @Test
    fun bytes() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("512 B", formatBytes(512))
        assertEquals("1.0 KB", formatBytes(1024))
        assertEquals("9.5 MB", formatBytes((9.5 * mb).toLong()))
        assertEquals("51 MB", formatBytes(51 * mb))
        assertEquals("1.5 GB", formatBytes(1536 * mb))
    }

    @Test
    fun speed() {
        assertEquals("2.0 MB/s", formatSpeed(2.0 * mb))
        assertEquals("850 KB/s", formatSpeed(850.0 * 1024))
    }

    @Test
    fun duration() {
        assertEquals("0:05", formatDuration(5))
        assertEquals("3:32", formatDuration(212))
        assertEquals("1:02:03", formatDuration(3723))
        assertEquals("3:32", formatDuration(211.6))
    }

    @Test
    fun eta() {
        assertEquals("0:45", formatEta(45))
        assertEquals("12:03", formatEta(723))
    }
}
