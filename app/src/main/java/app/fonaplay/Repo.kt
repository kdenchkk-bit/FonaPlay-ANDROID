package app.fonaplay

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Всё состояние приложения: аккаунт, избранное, плейлисты, статистика, волна, синхронизация. */
object Repo {
    lateinit var app: Context
    lateinit var store: Store
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var acc by mutableStateOf<Account?>(null)
    var cfg = JSONObject()
    var stats = JSONObject()
    val favorites = mutableStateListOf<Track>()
    val playlists = mutableStateListOf<PL>()
    val history = mutableStateListOf<Track>()
    var theme by mutableStateOf("ocean")
    var yLogin by mutableStateOf("")
    var scProfile by mutableStateOf("")
    var toast by mutableStateOf<String?>(null)
    var statsVersion by mutableIntStateOf(0)

    private var dir: File? = null
    private var dirty = false

    fun init(c: Context) {
        app = c.applicationContext
        store = Store(app)
        Offline.init()
        val last = store.data.optString("last")
        store.all().firstOrNull { it.id == last && !it.hasPw }?.let { open(it) }
    }

    fun open(a: Account) {
        val d = store.dir(a)
        dir = d
        cfg = runCatching { JSONObject(File(d, "config.json").readText()) }.getOrDefault(JSONObject())
        stats = runCatching { JSONObject(File(d, "stats.json").readText()) }.getOrDefault(JSONObject())
        favorites.clear(); playlists.clear(); history.clear()
        cfg.optJSONArray("favorites")?.objs()?.map(Track::from)?.let { favorites.addAll(it) }
        cfg.optJSONArray("history")?.objs()?.map(Track::from)?.let { history.addAll(it) }
        cfg.optJSONArray("playlists")?.objs()?.forEach { p ->
            playlists.add(PL(p.optString("name"), p.optJSONArray("tracks")?.objs()?.map(Track::from).orEmpty()))
        }
        theme = cfg.optString("theme", "ocean").takeIf { Pals.containsKey(it) } ?: "ocean"
        scProfile = cfg.optString("sc_profile")
        yLogin = cfg.optString("yandex_login")
        val tk = cfg.optString("yandex_token")
        if (tk.isNotEmpty() && cfg.optString("yandex_uid").isNotEmpty()) {
            Yandex.restore(tk, cfg.optString("yandex_uid"), yLogin)
        } else Yandex.logout()
        store.setLast(a.id)
        acc = a
    }

    fun logout() {
        saveAll()
        Pl.stopAll()
        Yandex.logout()
        acc = null
    }

    fun deleteCurrent() {
        val a = acc ?: return
        Pl.stopAll(); Yandex.logout(); acc = null
        store.delete(a)
    }

    // ------------------------------------------------------------------ сохранение
    fun saveCfg() {
        val d = dir ?: return
        cfg.put("favorites", JSONArray(favorites.map { it.toJson() }))
        cfg.put("history", JSONArray(history.map { it.toJson() }))
        cfg.put("playlists", JSONArray(playlists.map { JSONObject().put("name", it.name).put("tracks", JSONArray(it.tracks.map { t -> t.toJson() })) }))
        cfg.put("theme", theme).put("sc_profile", scProfile)
        runCatching { File(d, "config.json").writeText(cfg.toString()) }
    }

    fun flushStats() {
        val d = dir ?: return
        if (!dirty) return
        dirty = false
        runCatching { File(d, "stats.json").writeText(stats.toString()) }
        statsVersion++
    }

    fun saveAll() { saveCfg(); flushStats() }

    // ------------------------------------------------------------------ избранное / плейлисты
    fun isFav(t: Track) = favorites.any { it.key == t.key }

    fun toggleFav(t: Track) {
        val like = !isFav(t)
        if (like) favorites.add(0, t) else favorites.removeAll { it.key == t.key }
        saveCfg()
        if (t.source == "yandex" && Yandex.loggedIn) {
            scope.launch(Dispatchers.IO) { runCatching { Yandex.setLike(t, like) } }
        }
    }

    fun addToPlaylist(name: String, t: Track) {
        val i = playlists.indexOfFirst { it.name == name }
        if (i < 0) playlists.add(PL(name, listOf(t)))
        else if (playlists[i].tracks.none { it.key == t.key }) playlists[i] = PL(name, playlists[i].tracks + t)
        saveCfg()
    }

    fun createPlaylist(name: String, tracks: List<Track> = emptyList()): Boolean {
        val n = name.trim()
        if (n.isEmpty() || playlists.any { it.name.equals(n, true) }) return false
        playlists.add(PL(n, tracks)); saveCfg(); return true
    }

    fun removeFromPlaylist(name: String, t: Track) {
        val i = playlists.indexOfFirst { it.name == name }
        if (i >= 0) { playlists[i] = PL(name, playlists[i].tracks.filter { it.key != t.key }); saveCfg() }
    }

    fun deletePlaylist(name: String) { playlists.removeAll { it.name == name }; saveCfg() }

    fun pushHistory(t: Track) {
        history.removeAll { it.key == t.key }
        history.add(0, t)
        while (history.size > 40) history.removeAt(history.size - 1)
    }

    // ------------------------------------------------------------------ статистика (формат stats.json как на ПК)
    private var curKey = ""
    private var curMs = 0L
    private var counted = false
    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun addTime(t: Track, ms: Int) {
        if (acc == null) return
        if (t.key != curKey) {
            curKey = t.key; curMs = 0; counted = false
            stats.obj("meta").put(t.key, JSONObject().put("t", t.title).put("a", t.artist).put("s", t.source).put("d", t.durationMs))
        }
        val now = Date()
        val day = stats.obj("days").obj(dayFmt.format(now))
        day.put("ms", day.optLong("ms") + ms)
        val h = day.optJSONArray("h") ?: JSONArray(List(24) { 0 }).also { day.put("h", it) }
        val hour = SimpleDateFormat("H", Locale.US).format(now).toInt()
        h.put(hour, h.optLong(hour) + ms)
        val tr = day.obj("tr")
        val e = tr.optJSONArray(t.key) ?: JSONArray(listOf(0, 0)).also { tr.put(t.key, it) }
        e.put(0, e.optLong(0) + ms)
        curMs += ms
        if (!counted && curMs >= minOf(30000L, maxOf(8000L, (if (t.durationMs > 0) t.durationMs else 60000L) / 2))) {
            counted = true
            day.put("plays", day.optInt("plays") + 1)
            e.put(1, e.optInt(1) + 1)
        }
        dirty = true
    }

    // ------------------------------------------------------------------ сервисы
    fun connectYandex(token: String) {
        Yandex.connect(token)
        cfg.put("yandex_token", Yandex.token).put("yandex_uid", Yandex.uid).put("yandex_login", Yandex.login)
        yLogin = Yandex.login
        saveCfg()
    }

    fun disconnectYandex() {
        Yandex.logout(); yLogin = ""
        cfg.remove("yandex_token"); cfg.remove("yandex_uid"); cfg.remove("yandex_login")
        saveCfg()
    }

    private val MOODS = listOf("lofi chill beats", "synthwave", "phonk", "chillhop", "indie electronic",
        "ambient focus", "deep house", "russian rap", "rock hits", "pop hits")

    /** «Моя волна»: микс из источника, перемешанный и без повторов. */
    suspend fun buildWave(source: String, n: Int = 120): List<Track> = withContext(Dispatchers.IO) {
        val moods = MOODS.shuffled()
        val jobs: List<() -> List<Track>> = when (source) {
            "yandex" -> {
                if (!Yandex.loggedIn) throw IllegalStateException("Яндекс Музыка не подключена (Профиль → Сервисы)")
                listOf({ Yandex.likedSample(60) }, { Yandex.chart(70) }, { Yandex.similarToLiked(3, 25) }) +
                    moods.take(3).map { q -> { Yandex.search(q, 30) } }
            }
            "soundcloud" -> {
                val p = scProfile
                (if (p.isNotBlank()) listOf<() -> List<Track>>({ SoundCloud.userLikes(p, 60) }) else emptyList<() -> List<Track>>()) +
                    moods.take(4).map { q -> { SoundCloud.search(q, 45) } }
            }
            else -> listOf({ scanLocal(app) })
        }
        val results = coroutineScope { jobs.map { j -> async(Dispatchers.IO) { runCatching { j() } } }.awaitAll() }
        val pool = results.flatMap { it.getOrDefault(emptyList()) }.shuffled().distinctBy { it.key }.take(n)
        if (pool.isEmpty()) throw (results.firstNotNullOfOrNull { it.exceptionOrNull() }
            ?: IllegalStateException("Не удалось собрать волну — проверь источник и подключение"))
        pool
    }

    /** Подтягивает музыку из Яндекса и SoundCloud в локальные плейлисты. */
    suspend fun syncMusic(): String {
        val found = mutableListOf<Pair<String, List<Track>>>()
        val errs = mutableListOf<String>()
        withContext(Dispatchers.IO) {
            if (Yandex.loggedIn) {
                runCatching { found += "Я.Музыка · Любимые" to Yandex.liked(500) }.onFailure { errs += "Яндекс: ${it.message}" }
                runCatching {
                    for (p in Yandex.playlists()) {
                        runCatching { found += "Я.Музыка · ${p.title}" to Yandex.playlistTracks(p.kind) }
                    }
                }
            }
            if (scProfile.isNotBlank()) {
                runCatching { found += "SoundCloud · Лайки" to SoundCloud.userLikes(scProfile, 200) }
                    .onFailure { errs += "SoundCloud: ${it.message}" }
            }
        }
        var total = 0
        for ((name, tracks) in found) {
            if (tracks.isEmpty()) continue
            total += tracks.size
            val i = playlists.indexOfFirst { it.name == name }
            if (i >= 0) playlists[i] = PL(name, tracks) else playlists.add(PL(name, tracks))
        }
        saveCfg()
        return if (found.isEmpty() && errs.isEmpty()) "Подключи Яндекс Музыку или укажи профиль SoundCloud"
        else "Готово: $total треков в ${found.size} плейлистах" + if (errs.isNotEmpty()) "\n" + errs.joinToString("\n") else ""
    }
}
