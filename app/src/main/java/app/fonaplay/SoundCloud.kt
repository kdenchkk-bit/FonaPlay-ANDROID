package app.fonaplay

import org.json.JSONObject

/** SoundCloud через внутренний API сайта (api-v2) с автоматически добытым client_id. */
object SoundCloud {
    private var cid: String? = null

    @Synchronized
    private fun clientId(): String {
        cid?.let { return it }
        val html = Net.get("https://soundcloud.com")
        val scripts = Regex("https://a-v2\\.sndcdn\\.com/assets/[\\w\\-.]+\\.js").findAll(html).map { it.value }.toList().reversed()
        for (s in scripts) {
            val js = runCatching { Net.get(s) }.getOrNull() ?: continue
            Regex("client_id[:=]\\s*\"(\\w{32})\"").find(js)?.let { cid = it.groupValues[1]; return it.groupValues[1] }
        }
        throw IllegalStateException("Не удалось подключиться к SoundCloud")
    }

    private fun url(path: String): String =
        "https://api-v2.soundcloud.com$path${if (path.contains('?')) '&' else '?'}client_id=${clientId()}"

    private fun api(path: String): JSONObject {
        val s = try { Net.get(url(path)) } catch (e: HttpEx) {
            if (e.code == 401 || e.code == 403) { cid = null; Net.get(url(path)) } else throw e
        }
        return JSONObject(s)
    }

    fun conv(o: JSONObject): Track? {
        if (o.optString("title").isEmpty() || o.optString("policy") == "BLOCK") return null
        val art = o.optString("artwork_url").takeIf { it.isNotEmpty() && it != "null" }
            ?: o.optJSONObject("user")?.optString("avatar_url").orEmpty()
        return Track("soundcloud", o.optLong("id").toString(), o.optString("title"),
            o.optJSONObject("user")?.optString("username").orEmpty().ifEmpty { "—" },
            o.optLong("full_duration", o.optLong("duration")), art.replace("-large", "-t500x500"),
            o.optString("permalink_url"))
    }

    fun search(q: String, limit: Int = 30): List<Track> {
        if (q.startsWith("http")) return fromLink(q).second
        return api("/search/tracks?q=${Net.enc(q)}&limit=$limit").optJSONArray("collection")?.objs()
            ?.mapNotNull(::conv).orEmpty()
    }

    fun userLikes(profile: String, limit: Int = 100): List<Track> {
        val link = if (profile.startsWith("http")) profile else "https://soundcloud.com/" + profile.trimStart('@', '/')
        val id = api("/resolve?url=${Net.enc(link)}").optLong("id")
        return api("/users/$id/likes?limit=$limit").optJSONArray("collection")?.objs()
            ?.mapNotNull { it.optJSONObject("track")?.let(::conv) }.orEmpty()
    }

    /** Ссылка на трек, плейлист или профиль -> (название, треки). */
    fun fromLink(link: String): Pair<String, List<Track>> {
        val r = api("/resolve?url=${Net.enc(link)}")
        return when (r.optString("kind")) {
            "track" -> r.optString("title") to listOfNotNull(conv(r))
            "playlist" -> {
                val items = r.optJSONArray("tracks")?.objs().orEmpty()
                val full = items.filter { it.optString("title").isNotEmpty() }.mapNotNull(::conv)
                val stubs = items.filter { it.optString("title").isEmpty() }.map { it.optLong("id") }
                val rest = stubs.chunked(30).flatMap { ids ->
                    val arr = org.json.JSONArray(Net.get(url("/tracks?ids=${ids.joinToString(",")}")))
                    arr.objs().mapNotNull(::conv)
                }
                r.optString("title").ifEmpty { "Импорт" } to (full + rest)
            }
            "user" -> "Лайки · ${r.optString("username")}" to userLikes(link)
            else -> throw IllegalArgumentException("Не понимаю эту ссылку SoundCloud")
        }
    }

    /** Прямая ссылка на progressive-поток (mp3). Только HLS и DRM-треки пропускаются. */
    fun streamUrl(t: Track): String {
        val info = api("/tracks/${t.id}")
        val auth = info.optString("track_authorization")
        val tc = info.optJSONObject("media")?.optJSONArray("transcodings")?.objs().orEmpty()
        val prog = tc.firstOrNull { it.optJSONObject("format")?.optString("protocol") == "progressive" }
            ?: throw IllegalStateException("У трека нет прямого потока (HLS/DRM) — пропускаю")
        val u = prog.getString("url") + "?client_id=${clientId()}&track_authorization=$auth"
        return JSONObject(Net.get(u)).getString("url")
    }
}
