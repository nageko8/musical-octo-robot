package yoinks.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChoicesTest {
    private val audio = MediaFormat("140", ext = "m4a", vcodec = "none", acodec = "mp4a.40.2", abr = 129.0, filesize = 3_000_000)
    private val weakAudio = MediaFormat("139", ext = "m4a", vcodec = "none", acodec = "mp4a.40.5", abr = 48.0, filesize = 1_000_000)

    @Test
    fun oneChoicePerHeightSortedDescendingPlusMp3() {
        val info = MediaInfo(
            formats = listOf(
                audio,
                MediaFormat("137", ext = "mp4", height = 1080, vcodec = "avc1.640028", acodec = "none", tbr = 4000.0, filesize = 50_000_000),
                MediaFormat("248", ext = "webm", height = 1080, vcodec = "vp9", acodec = "none", tbr = 9000.0, filesize = 40_000_000),
                MediaFormat("136", ext = "mp4", height = 720, vcodec = "avc1.4d401f", acodec = "none", tbr = 2000.0),
                MediaFormat("18", ext = "mp4", height = 360, vcodec = "avc1.42001E", acodec = "mp4a.40.2", tbr = 500.0, filesizeApprox = 8_000_000),
                MediaFormat("sb0", ext = "mhtml", height = 90, vcodec = "none", acodec = "none"),
            ),
        )
        val choices = buildChoices(info)

        assertEquals(listOf(1080, 720, 360, null), choices.map { it.height })
        assertEquals(listOf("video-1080", "video-720", "video-360", "audio-mp3"), choices.map { it.id })
        // mp4 + avc beats the higher-bitrate webm; audio is added because the video has none
        assertEquals(53_000_000L, choices[0].estimatedBytes)
        // no size known for the 720p video
        assertNull(choices[1].estimatedBytes)
        // 360p already has audio, filesize_approx is used
        assertEquals(8_000_000L, choices[2].estimatedBytes)
        assertEquals("1080p", choices[0].resolution)
        assertEquals("MP4", choices[0].format)
        assertEquals(videoArgs(1080), choices[0].args)
        assertEquals(
            listOf("-f", "bv*[height=1080]+ba/b[height=1080]/bv*[height<=1080]+ba/b", "--merge-output-format", "mp4"),
            choices[0].args,
        )

        val mp3 = choices.last()
        assertEquals(ChoiceKind.AUDIO, mp3.kind)
        assertEquals("MP3", mp3.format)
        assertEquals(3_000_000L, mp3.estimatedBytes)
        assertEquals(listOf("-f", "ba/b", "-x", "--audio-format", "mp3", "--audio-quality", "0"), mp3.args)
    }

    @Test
    fun picksBestAudioByBitrate() {
        val info = MediaInfo(formats = listOf(weakAudio, audio))
        assertEquals(3_000_000L, buildChoices(info).last().estimatedBytes)
    }

    @Test
    fun atMostEightHeights() {
        val formats = (1..12).map { MediaFormat("v$it", ext = "mp4", height = it * 100, vcodec = "avc1", acodec = "mp4a") }
        val videos = buildChoices(MediaInfo(formats = formats)).filter { it.kind == ChoiceKind.VIDEO }
        assertEquals(8, videos.size)
        assertEquals(1200, videos.first().height)
        assertEquals(500, videos.last().height)
    }

    @Test
    fun noHeightsGivesBestAvailable() {
        val info = MediaInfo(formats = listOf(MediaFormat("http-2176", ext = "mp4")))
        val choices = buildChoices(info)
        assertEquals(2, choices.size)
        assertEquals("video-best", choices[0].id)
        assertNull(choices[0].resolution)
        assertEquals(listOf("-f", "bv*+ba/b", "--merge-output-format", "mp4"), choices[0].args)
        assertEquals("audio-mp3", choices[1].id)
    }

    @Test
    fun noFormatsStillOffersBestAndMp3() {
        assertEquals(listOf("video-best", "audio-mp3"), buildChoices(MediaInfo()).map { it.id })
    }

    @Test
    fun audioOnlySitesOnlyOfferMp3() {
        assertEquals(listOf("audio-mp3"), buildChoices(MediaInfo(formats = listOf(audio))).map { it.id })
    }
}
