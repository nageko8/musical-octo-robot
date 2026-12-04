package app.yoinks

import org.json.JSONArray
import org.json.JSONObject
import yoinks.core.MediaFormat
import yoinks.core.MediaInfo

/** Maps yt-dlp's `-J` JSON to [MediaInfo]. */
internal object MediaInfoJson {
    fun parse(json: JSONObject): MediaInfo {
        val formats = json.optJSONArray("formats")?.objects()?.map(::parseFormat)
            // Single-format extractors put the format fields at the top level.
            ?: if (json.has("url")) listOf(parseFormat(json)) else emptyList()
        return MediaInfo(
            id = json.str("id"),
            title = json.str("title") ?: json.str("fulltitle"),
            uploader = json.str("uploader") ?: json.str("channel") ?: json.str("uploader_id"),
            durationSeconds = json.dbl("duration"),
            thumbnail = json.str("thumbnail")
                ?: json.optJSONArray("thumbnails")?.objects()?.lastOrNull()?.str("url"),
            webpageUrl = json.str("webpage_url"),
            extractor = json.str("extractor_key") ?: json.str("extractor"),
            formats = formats,
        )
    }

    /** With `--no-playlist` some sites still return a playlist (e.g. a post with several videos). */
    fun firstEntry(json: JSONObject): JSONObject? =
        if (json.optString("_type") == "playlist") {
            json.optJSONArray("entries")?.objects()?.firstOrNull()
        } else {
            json
        }

    private fun parseFormat(f: JSONObject) = MediaFormat(
        formatId = f.str("format_id") ?: "",
        ext = f.str("ext"),
        height = f.dbl("height")?.toInt(),
        vcodec = f.str("vcodec"),
        acodec = f.str("acodec"),
        tbr = f.dbl("tbr"),
        abr = f.dbl("abr"),
        filesize = f.dbl("filesize")?.toLong(),
        filesizeApprox = f.dbl("filesize_approx")?.toLong(),
    )

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONObject.str(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

    private fun JSONObject.dbl(key: String): Double? =
        if (isNull(key)) {
            null
        } else {
            when (val v = opt(key)) {
                is Number -> v.toDouble()
                is String -> v.toDoubleOrNull()
                else -> null
            }?.takeIf { it.isFinite() }
        }
}
