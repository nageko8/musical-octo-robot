package yoinks.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinksTest {
    @Test
    fun detectsPlatforms() {
        assertEquals(Platform.YOUTUBE, detectPlatform("https://www.youtube.com/watch?v=abc").platform)
        assertEquals(Platform.YOUTUBE, detectPlatform("https://youtu.be/abc").platform)
        assertEquals(Platform.YOUTUBE, detectPlatform("https://music.youtube.com/watch?v=abc").platform)
        assertEquals(Platform.X, detectPlatform("https://x.com/user/status/1").platform)
        assertEquals(Platform.X, detectPlatform("https://mobile.twitter.com/user/status/1").platform)
        assertEquals(Platform.INSTAGRAM, detectPlatform("https://www.instagram.com/reel/xyz/").platform)
        assertEquals(Platform.THREADS, detectPlatform("https://www.threads.net/@u/post/1").platform)
        assertEquals(Platform.THREADS, detectPlatform("https://www.threads.com/@u/post/1").platform)
        assertEquals(Platform.TIKTOK, detectPlatform("https://vm.tiktok.com/ZM123/").platform)
        assertEquals(Platform.VIMEO, detectPlatform("https://vimeo.com/123").platform)
        assertEquals(Platform.TWITCH, detectPlatform("https://clips.twitch.tv/abc").platform)
        assertEquals(Platform.REDDIT, detectPlatform("https://redd.it/abc").platform)
        assertEquals(Platform.FACEBOOK, detectPlatform("https://fb.watch/abc").platform)
        assertEquals("YouTube", detectPlatform("https://youtu.be/abc").name)
    }

    @Test
    fun genericHost() {
        val p = detectPlatform("https://www.dailymotion.com/video/x1")
        assertEquals(Platform.OTHER, p.platform)
        assertEquals("dailymotion.com", p.name)
        assertEquals(Platform.OTHER, detectPlatform("https://notyoutube.com/x").platform)
        assertEquals(DetectedPlatform(Platform.OTHER, ""), detectPlatform("hola"))
    }

    @Test
    fun extractsUrlFromSharedText() {
        assertEquals("https://youtu.be/abc", extractUrl("Mirá esto: https://youtu.be/abc."))
        assertEquals("https://x.com/u/status/1", extractUrl("(https://x.com/u/status/1)"))
        assertEquals("https://example.com/a?b=1&c=2", extractUrl("\"https://example.com/a?b=1&c=2\"!"))
        assertEquals(
            "https://en.wikipedia.org/wiki/Foo_(bar)",
            extractUrl("see https://en.wikipedia.org/wiki/Foo_(bar), ok"),
        )
        assertEquals("http://a.com/1", extractUrl("first http://a.com/1 then https://b.com/2"))
        assertEquals("https://youtube.com/watch?v=x", extractUrl("youtube.com/watch?v=x"))
        assertNull(extractUrl("no hay links acá"))
        assertNull(extractUrl(""))
    }

    @Test
    fun probablyUrl() {
        assertTrue(isProbablyUrl("https://youtu.be/abc"))
        assertTrue(isProbablyUrl("  youtube.com/watch?v=x "))
        assertFalse(isProbablyUrl("hola mundo"))
        assertFalse(isProbablyUrl("mirá https://youtu.be/abc"))
        assertFalse(isProbablyUrl("https://"))
    }

    @Test
    fun history() {
        var h = emptyList<String>()
        h = addToHistory(h, "a")
        h = addToHistory(h, "b")
        h = addToHistory(h, "a")
        assertEquals(listOf("a", "b"), h)
        assertEquals(listOf("b"), removeFromHistory(h, "a"))

        val full = (1..60).fold(emptyList<String>()) { acc, i -> addToHistory(acc, "u$i") }
        assertEquals(HISTORY_LIMIT, full.size)
        assertEquals("u60", full.first())
        assertEquals("u11", full.last())
    }
}
