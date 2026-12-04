package yoinks.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadOutputParserTest {
    @Test
    fun templateMatchesSpec() {
        assertEquals(
            "download:YOINK|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s",
            PROGRESS_TEMPLATE,
        )
    }

    @Test
    fun parsesProgressAndParts() {
        val p = DownloadOutputParser()
        assertTrue(p.feed("[info] abc: Downloading 1 format(s): 137+140"))
        assertEquals(2, p.progress.partCount)
        assertEquals(DownloadPhase.STARTING, p.progress.phase)

        assertFalse(p.feed("[download] Destination: /w/Video.f137.mp4"))
        assertTrue(p.feed("YOINK|1048576|4194304|NA|2097152.5|2"))
        with(p.progress) {
            assertEquals(1_048_576L, downloadedBytes)
            assertEquals(4_194_304L, totalBytes)
            assertEquals(2_097_152.5, speedBytesPerSecond!!, 0.01)
            assertEquals(2L, etaSeconds)
            assertEquals(1, part)
            assertEquals(0.25f, fraction!!, 0.001f)
            assertEquals(DownloadPhase.DOWNLOADING, phase)
        }

        // Unknown total falls back to the estimate; NA speed/eta become null
        assertTrue(p.feed("YOINK|2000000|NA|5000000.0|NA|NA"))
        assertEquals(5_000_000L, p.progress.totalBytes)
        assertNull(p.progress.speedBytesPerSecond)
        assertNull(p.progress.etaSeconds)

        // Bytes go back down: second part (audio)
        p.feed("[download] Destination: /w/Video.f140.m4a")
        assertTrue(p.feed("YOINK|1024|100000|NA|NA|NA"))
        assertEquals(2, p.progress.part)
        assertEquals(2, p.progress.partCount)

        assertTrue(p.feed("[Merger] Merging formats into \"/w/Video.mp4\""))
        assertEquals(DownloadPhase.PROCESSING, p.progress.phase)
        assertFalse(p.feed("Deleting original file /w/Video.f137.mp4 (pass -k to keep)"))

        assertTrue(p.feed("/w/Video.mp4"))
        assertEquals("/w/Video.mp4", p.finalPath)

        assertEquals(listOf("/w/Video.f137.mp4", "/w/Video.f140.m4a", "/w/Video.mp4"), p.destinations.toList())
        assertTrue(p.cleanupPaths().containsAll(listOf("/w/Video.f137.mp4.part", "/w/Video.f137.mp4.ytdl", "/w/Video.mp4")))
    }

    @Test
    fun noTotalMeansNoFraction() {
        val p = DownloadOutputParser()
        p.feed("YOINK|500|NA|NA|100|NA")
        assertNull(p.progress.totalBytes)
        assertNull(p.progress.fraction)
    }

    @Test
    fun audioExtractionIsProcessing() {
        val p = DownloadOutputParser()
        p.feed("[info] abc: Downloading 1 format(s): 251")
        assertEquals(1, p.progress.partCount)
        p.feed("YOINK|10|100|NA|NA|NA")
        assertTrue(p.feed("[ExtractAudio] Destination: /w/Song.mp3"))
        assertEquals(DownloadPhase.PROCESSING, p.progress.phase)
        assertTrue("/w/Song.mp3" in p.destinations)
    }

    @Test
    fun ignoresNoise() {
        val p = DownloadOutputParser()
        assertFalse(p.feed(""))
        assertFalse(p.feed("[youtube] Extracting URL: https://youtu.be/x"))
        assertFalse(p.feed("YOINK|garbage"))
        assertNull(p.finalPath)
    }

    @Test
    fun cleansErrors() {
        assertEquals(
            "abc: Video unavailable",
            cleanYtDlpError("WARNING: something\nERROR: [youtube] abc: Video unavailable\n"),
        )
        assertEquals(
            "Unsupported URL: https://example.com",
            cleanYtDlpError("ERROR: first\nERROR: Unsupported URL: https://example.com"),
        )
        assertEquals("plain failure", cleanYtDlpError("plain failure\n"))
        assertNull(cleanYtDlpError("  "))
        assertNull(cleanYtDlpError(null))
    }
}
