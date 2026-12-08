package app.fonaplay

import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Загрузка треков в память телефона для прослушивания без интернета. */
object Offline {
    val tracks = mutableStateListOf<Track>()
    val progress = mutableStateMapOf<String, Float>()
    private val dir: File by lazy { File(Repo.app.filesDir, "offline").apply { mkdirs() } }

    private fun safe(k: String) = k.replace(Regex("[^A-Za-z0-9_.-]"), "_")
    fun fileFor(key: String) = File(dir, safe(key) + ".audio")
    fun has(t: Track) = tracks.any { it.key == t.key }
    fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    fun init() {
        tracks.clear()
        dir.listFiles { f -> f.name.endsWith(".json") }?.sortedByDescending { it.lastModified() }?.forEach { f ->
            runCatching {
                val t = Track.from(JSONObject(f.readText()))
                if (fileFor(t.key).exists()) tracks.add(t)
            }
        }
    }

    /** Блокирующая загрузка (вызывать из IO). */
    private fun download(t: Track): Track {
        progress[t.key] = 0f
        val url = if (t.source == "yandex") Yandex.streamUrl(t) else SoundCloud.streamUrl(t)
        val f = fileFor(t.key)
        val tmp = File(dir, f.name + ".part")
        val req = Request.Builder().url(url).header("User-Agent", Net.UA).build()
        Net.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw HttpEx(r.code, "HTTP ${r.code}")
            val body = r.body ?: throw IOException("Пустой ответ сервера")
            val total = body.contentLength()
            body.byteStream().use { ins ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(32 * 1024)
                    var n = 0L
                    while (true) {
                        val c = ins.read(buf)
                        if (c < 0) break
                        out.write(buf, 0, c)
                        n += c
                        if (total > 0) progress[t.key] = (n.toFloat() / total).coerceIn(0f, 1f)
                    }
                }
            }
        }
        if (!tmp.renameTo(f)) throw IOException("Не удалось сохранить файл")
        var cover = t.coverUrl
        if (cover.startsWith("http")) runCatching {
            val cf = File(dir, safe(t.key) + ".jpg")
            Net.client.newCall(Request.Builder().url(cover).build()).execute().use { r ->
                if (r.isSuccessful) { cf.writeBytes(r.body!!.bytes()); cover = Uri.fromFile(cf).toString() }
            }
        }
        val saved = t.copy(coverUrl = cover)
        File(dir, safe(t.key) + ".json").writeText(saved.toJson().toString())
        return saved
    }

    fun start(t: Track) {
        if (t.source == "local" || has(t) || progress.containsKey(t.key)) return
        Repo.toast = "Скачиваю: ${t.title}"
        Repo.scope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { download(t) }
                tracks.add(0, saved)
                Repo.toast = "Скачано: ${t.title}"
            } catch (e: Exception) {
                Repo.toast = "Не скачалось: ${e.message ?: "ошибка"}"
            } finally { progress.remove(t.key) }
        }
    }

    fun startAll(list: List<Track>) {
        val todo = list.filter { it.source != "local" && !has(it) }
        if (todo.isEmpty()) { Repo.toast = "Всё уже скачано"; return }
        Repo.toast = "Скачиваю треков: ${todo.size}…"
        Repo.scope.launch {
            var ok = 0
            for (t in todo) {
                if (progress.containsKey(t.key)) continue
                try {
                    val saved = withContext(Dispatchers.IO) { download(t) }
                    tracks.add(0, saved); ok++
                } catch (_: Exception) {
                } finally { progress.remove(t.key) }
            }
            Repo.toast = "Скачано треков: $ok из ${todo.size}"
        }
    }

    fun delete(t: Track) {
        val s = safe(t.key)
        listOf(".audio", ".json", ".jpg").forEach { File(dir, s + it).delete() }
        tracks.removeAll { it.key == t.key }
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        tracks.clear()
    }
}
