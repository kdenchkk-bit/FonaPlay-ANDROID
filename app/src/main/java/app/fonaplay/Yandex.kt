package app.fonaplay

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class YPl(val kind: String, val title: String, val count: Int)

/** Яндекс Музыка через неофициальный REST API (тот же, что использует библиотека yandex-music). */
object Yandex {
    const val OAUTH_URL = "https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d"
    private const val BASE = "https://api.music.yandex.net"
    private const val SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA"

    var token = ""
    var uid = ""
    var login = ""
    val loggedIn: Boolean get() = token.isNotEmpty() && uid.isNotEmpty()

    private fun hdr() = mapOf(
        "Authorization" to "OAuth $token",
        "X-Yandex-Music-Client" to "YandexMusicAndroid/24023231",
    )

    private fun call(path: String, form: Map<String, String>? = null): Any {
        val s = if (form == null) Net.get(BASE + path, hdr()) else Net.post(BASE + path, form, hdr())
        return JSONObject(s).get("result")
    }

    private fun need() { if (!loggedIn) throw IllegalStateException("Яндекс Музыка не подключена (Профиль → Сервисы)") }

    fun restore(token: String, uid: String, login: String) { this.token = token; this.uid = uid; this.login = login }
    fun logout() { token = ""; uid = ""; login = "" }

    /** Проверяет токен и запоминает uid. */
    fun connect(tk: String) {
        token = tk.trim()
        try {
            val acc = (call("/account/status") as JSONObject).getJSONObject("account")
            uid = acc.optString("uid")
            login = acc.optString("login").ifEmpty { acc.optString("displayName") }
            if (uid.isEmpty()) throw IllegalStateException("Не удалось определить аккаунт")
        } catch (e: Exception) {
            token = ""; uid = ""; login = ""
            throw e
        }
    }

    fun conv(o: JSONObject): Track {
        val id = o.optString("id")
        val alb = o.optJSONArray("albums")?.optJSONObject(0)?.optString("id").orEmpty()
        val artists = o.optJSONArray("artists")?.objs()?.map { it.optString("name") }?.filter { it.isNotEmpty() }
            ?.joinToString(", ").orEmpty().ifEmpty { "—" }
        val cu = o.optString("coverUri")
        val cover = if (cu.isNotEmpty()) "https://" + cu.replace("%%", "400x400") else ""
        return Track("yandex", if (alb.isNotEmpty()) "$id:$alb" else id,
            o.optString("title").ifEmpty { "Без названия" }, artists, o.optLong("durationMs"), cover)
    }

    private fun tracksByIds(ids: List<String>): List<Track> =
        ids.chunked(100).flatMap { part ->
            (call("/tracks", mapOf("track-ids" to part.joinToString(","))) as JSONArray).objs().map(::conv)
        }

    fun search(q: String, limit: Int = 30): List<Track> {
        need()
        val r = call("/search?text=${Net.enc(q)}&type=track&page=0") as JSONObject
        return r.optJSONObject("tracks")?.optJSONArray("results")?.objs()?.take(limit)?.map(::conv).orEmpty()
    }

    private fun likedIds(): List<String> {
        need()
        val r = call("/users/$uid/likes/tracks") as JSONObject
        return r.getJSONObject("library").optJSONArray("tracks")?.objs()?.map {
            val a = it.optString("albumId")
            if (a.isNotEmpty()) "${it.optString("id")}:$a" else it.optString("id")
        }.orEmpty()
    }

    fun liked(limit: Int = 500): List<Track> = tracksByIds(likedIds().take(limit))
    fun likedSample(n: Int = 60): List<Track> = tracksByIds(likedIds().shuffled().take(n))

    fun similarToLiked(seeds: Int = 3, per: Int = 25): List<Track> {
        val out = mutableListOf<Track>()
        for (id in likedIds().take(200).shuffled().take(seeds)) {
            runCatching {
                val r = call("/tracks/${id.substringBefore(":")}/similar") as JSONObject
                out += r.optJSONArray("similarTracks")?.objs()?.take(per)?.map(::conv).orEmpty()
            }
        }
        return out
    }

    fun chart(limit: Int = 50): List<Track> {
        need()
        val r = call("/landing3/chart") as JSONObject
        return r.getJSONObject("chart").optJSONArray("tracks")?.objs()?.take(limit)
            ?.mapNotNull { it.optJSONObject("track") }?.map(::conv).orEmpty()
    }

    fun playlists(): List<YPl> {
        need()
        return (call("/users/$uid/playlists/list") as JSONArray).objs()
            .map { YPl(it.optString("kind"), it.optString("title"), it.optInt("trackCount")) }
    }

    fun playlistTracks(kind: String, owner: String = uid): List<Track> {
        need()
        val pl = call("/users/$owner/playlists/$kind") as JSONObject
        val items = pl.optJSONArray("tracks")?.objs().orEmpty()
        val ready = items.mapNotNull { it.optJSONObject("track") }
        if (ready.size == items.size) return ready.map(::conv)
        return tracksByIds(items.map {
            val a = it.optString("albumId")
            if (a.isNotEmpty()) "${it.optString("id")}:$a" else it.optString("id")
        })
    }

    /** Ссылка на плейлист или альбом Яндекс Музыки -> (название, треки). */
    fun fromLink(url: String): Pair<String, List<Track>> {
        need()
        Regex("users/([^/]+)/playlists/(\\d+)").find(url)?.let {
            val owner = it.groupValues[1]; val kind = it.groupValues[2]
            val title = (call("/users/$owner/playlists/$kind") as JSONObject).optString("title").ifEmpty { "Импорт" }
            return title to playlistTracks(kind, owner)
        }
        Regex("album/(\\d+)").find(url)?.let {
            val al = call("/albums/${it.groupValues[1]}/with-tracks") as JSONObject
            val tracks = al.optJSONArray("volumes")?.let { v ->
                (0 until v.length()).flatMap { i -> v.getJSONArray(i).objs().map(::conv) }
            }.orEmpty()
            return al.optString("title").ifEmpty { "Альбом" } to tracks
        }
        throw IllegalArgumentException("Нужна ссылка на плейлист или альбом Яндекс Музыки")
    }

    fun setLike(t: Track, like: Boolean) {
        need()
        val path = if (like) "/users/$uid/likes/tracks/add-multiple" else "/users/$uid/likes/tracks/remove"
        call(path, mapOf("track-ids" to t.id.substringBefore(":")))
    }

    fun streamUrl(t: Track): String {
        need()
        val id = t.id.substringBefore(":")
        val infos = (call("/tracks/$id/download-info") as JSONArray).objs()
        if (infos.isEmpty()) throw IllegalStateException("Нет доступа к треку (нужна подписка Плюс?)")
        val mp3 = infos.filter { it.optString("codec") == "mp3" }.ifEmpty { infos }
        val best = mp3.maxByOrNull { it.optInt("bitrateInKbps") }!!
        val xml = Net.get(best.getString("downloadInfoUrl"), hdr())
        fun tag(n: String) = Regex("<$n>(.*?)</$n>").find(xml)?.groupValues?.get(1)
            ?: throw IllegalStateException("Неожиданный ответ Яндекса")
        val host = tag("host"); val path = tag("path"); val ts = tag("ts"); val s = tag("s")
        val md = MessageDigest.getInstance("MD5").digest((SIGN_SALT + path.substring(1) + s).toByteArray())
        return "https://$host/get-mp3/${md.toHex()}/$ts$path"
    }
}
