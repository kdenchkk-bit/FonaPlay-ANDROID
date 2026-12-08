package app.fonaplay

import org.json.JSONArray
import org.json.JSONObject

/** Формат совпадает с Track.to_dict() из ПК-версии. */
data class Track(
    val source: String,
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long = 0,
    val coverUrl: String = "",
    val url: String = "",
) {
    val key: String get() = "$source:$id"

    fun toJson(): JSONObject = JSONObject()
        .put("source", source).put("id", id).put("title", title).put("artist", artist)
        .put("duration_ms", durationMs).put("cover_url", coverUrl).put("url", url)

    companion object {
        fun from(o: JSONObject) = Track(
            o.optString("source", "local"), o.optString("id"), o.optString("title"),
            o.optString("artist"), o.optLong("duration_ms"), o.optString("cover_url"), o.optString("url"),
        )
    }
}

data class PL(val name: String, val tracks: List<Track>)

fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

fun fmtDuration(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    return when {
        h >= 100 -> "$h ч"
        h > 0 -> "$h ч ${m.toString().padStart(2, '0')} мин"
        m > 0 -> "$m мин"
        else -> "$s с"
    }
}

fun JSONArray.objs(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONObject.obj(k: String): JSONObject = optJSONObject(k) ?: JSONObject().also { put(k, it) }
fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
fun String.hexToBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
