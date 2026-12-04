package yoinks.core

enum class Platform(val displayName: String, internal val domains: List<String>) {
    YOUTUBE("YouTube", listOf("youtube.com", "youtu.be", "youtube-nocookie.com")),
    X("X", listOf("x.com", "twitter.com")),
    INSTAGRAM("Instagram", listOf("instagram.com", "instagr.am")),
    THREADS("Threads", listOf("threads.net", "threads.com")),
    TIKTOK("TikTok", listOf("tiktok.com")),
    VIMEO("Vimeo", listOf("vimeo.com")),
    TWITCH("Twitch", listOf("twitch.tv")),
    REDDIT("Reddit", listOf("reddit.com", "redd.it")),
    FACEBOOK("Facebook", listOf("facebook.com", "fb.watch", "fb.com")),
    OTHER("", emptyList()),
}

/** [name] is the platform name, or the bare host for [Platform.OTHER] (empty if unknown). */
data class DetectedPlatform(val platform: Platform, val name: String)

private val HOST_REGEX = Regex("""^(?:[a-zA-Z][a-zA-Z0-9+.-]*://)?(?:[^@/?#\s]*@)?([^/:?#\s]+)""")

fun hostOf(url: String): String? =
    HOST_REGEX.find(url.trim())?.groupValues?.get(1)
        ?.lowercase()
        ?.trimEnd('.')
        ?.takeIf { it.contains('.') }

fun detectPlatform(url: String): DetectedPlatform {
    val host = hostOf(url) ?: return DetectedPlatform(Platform.OTHER, "")
    val platform = Platform.entries.firstOrNull { p ->
        p.domains.any { host == it || host.endsWith(".$it") }
    }
    return if (platform != null) {
        DetectedPlatform(platform, platform.displayName)
    } else {
        DetectedPlatform(Platform.OTHER, host.removePrefix("www."))
    }
}

private val URL_REGEX = Regex("""https?://[^\s<>"'`]+""", RegexOption.IGNORE_CASE)
private val BARE_URL_REGEX =
    Regex("""^(?:www\.)?[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,}(?:/\S*)?$""", RegexOption.IGNORE_CASE)
private const val TRAILING_PUNCTUATION = ".,;:!?'\"»”’…)]}>"

private fun trimTrailingPunctuation(url: String): String {
    var result = url
    while (result.isNotEmpty() && result.last() in TRAILING_PUNCTUATION) {
        val last = result.last()
        // Keep balanced closing brackets, e.g. https://en.wikipedia.org/wiki/Foo_(bar)
        if (last == ')' && result.count { it == '(' } >= result.count { it == ')' }) break
        if (last == ']' && result.count { it == '[' } >= result.count { it == ']' }) break
        result = result.dropLast(1)
    }
    return result
}

/** True when the whole text is a single link (with or without scheme). */
fun isProbablyUrl(text: String): Boolean {
    val t = text.trim()
    if (t.isEmpty() || t.any { it.isWhitespace() }) return false
    if (t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)) {
        return hostOf(t) != null
    }
    return BARE_URL_REGEX.matches(t)
}

/**
 * First http(s) link in shared text ("Look at this! https://youtu.be/x."), without the
 * trailing punctuation. A bare "youtube.com/watch?v=x" gets an https:// prefix.
 */
fun extractUrl(text: String): String? {
    URL_REGEX.findAll(text).forEach { match ->
        val url = trimTrailingPunctuation(match.value)
        if (hostOf(url) != null) return url
    }
    val t = text.trim()
    return if (BARE_URL_REGEX.matches(t)) "https://${trimTrailingPunctuation(t)}" else null
}

const val HISTORY_LIMIT = 50

/** Most recent first, no duplicates, at most [limit] entries. */
fun addToHistory(history: List<String>, url: String, limit: Int = HISTORY_LIMIT): List<String> =
    (listOf(url) + history.filter { it != url }).take(limit)

fun removeFromHistory(history: List<String>, url: String): List<String> = history.filter { it != url }
