package app.fonaplay

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Account(val data: JSONObject) {
    val id: String get() = data.optString("id")
    val username: String get() = data.optString("username")
    val name: String get() = data.optString("name").ifEmpty { username }
    val hasPw: Boolean get() = data.optJSONObject("pw") != null
}

/** Пароли в том же формате, что и в ПК-версии: PBKDF2-SHA256 + соль. */
object Crypto {
    private const val ITER = 150000
    private fun hash(pw: String, salt: ByteArray, iter: Int): String =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pw.toCharArray(), salt, iter, 256)).encoded.toHex()

    fun make(pw: String): JSONObject {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return JSONObject().put("algo", "pbkdf2_sha256").put("iter", ITER)
            .put("salt", salt.toHex()).put("hash", hash(pw, salt, ITER))
    }

    fun check(pw: String, rec: JSONObject?): Boolean {
        if (rec == null) return true
        return runCatching { hash(pw, rec.getString("salt").hexToBytes(), rec.optInt("iter", ITER)) == rec.getString("hash") }
            .getOrDefault(false)
    }
}

class Store(ctx: Context) {
    private val root = File(ctx.filesDir, "users").apply { mkdirs() }
    private val file = File(ctx.filesDir, "accounts.json")
    var data: JSONObject = JSONObject().put("version", 1).put("accounts", JSONArray()).put("last", "")

    init { runCatching { data = JSONObject(file.readText()) } }

    fun save() { runCatching { file.writeText(data.toString()) } }
    fun all(): List<Account> = data.optJSONArray("accounts")?.objs()?.map(::Account).orEmpty()
    fun dir(a: Account): File = File(root, a.id).apply { mkdirs() }
    fun find(u: String): Account? = all().firstOrNull { it.username.equals(u, true) }
    fun setLast(id: String) { data.put("last", id); save() }

    private fun slug(s: String) = s.lowercase().replace(" ", "_").replace(Regex("[^a-z0-9_]"), "")

    fun create(username: String, name: String, pw: String): Account {
        val u = slug(username)
        if (u.length < 3) throw IllegalArgumentException("Ник: от 3 символов, латиница, цифры и _")
        if (find(u) != null) throw IllegalArgumentException("Такой ник уже занят")
        if (name.isBlank()) throw IllegalArgumentException("Введи имя")
        val d = JSONObject().put("id", UUID.randomUUID().toString().replace("-", "")).put("username", u)
            .put("name", name.trim()).put("email", "").put("avatar", "")
            .put("pw", if (pw.isNotEmpty()) Crypto.make(pw) else JSONObject.NULL)
            .put("created", System.currentTimeMillis() / 1000).put("last_login", 0).put("schema", 1)
            .put("cloud", JSONObject().put("linked", false))
        data.getJSONArray("accounts").put(d)
        save()
        return Account(d)
    }

    fun delete(a: Account) {
        val arr = data.getJSONArray("accounts")
        val keep = JSONArray()
        arr.objs().filter { it.optString("id") != a.id }.forEach { keep.put(it) }
        data.put("accounts", keep)
        if (data.optString("last") == a.id) data.put("last", "")
        save()
        dir(a).deleteRecursively()
    }

    /** Файл аккаунта: zip с account.json, config.json, stats.json — совместим с ПК-версией. */
    fun export(a: Account, out: OutputStream, cfg: JSONObject, stats: JSONObject) {
        ZipOutputStream(out).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            val meta = JSONObject(a.data.toString()).put("avatar", "").put("fonaplay_account", 1)
            put("account.json", meta.toString(2))
            val c = JSONObject(cfg.toString())
            c.remove("yandex_token"); c.remove("yandex_uid"); c.remove("yandex_login")
            put("config.json", c.toString())
            put("stats.json", stats.toString())
        }
    }

    fun import(inp: InputStream): Account {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(inp).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (!e.isDirectory && e.name.length < 100 && !e.name.contains("/")) files[e.name] = z.readBytes()
                e = z.nextEntry
            }
        }
        val meta = files["account.json"]?.let { JSONObject(String(it)) }
        if (meta == null || !meta.has("fonaplay_account")) throw IllegalArgumentException("Это не файл аккаунта FonaPlay")
        var base = slug(meta.optString("username", "listener")).take(16).ifEmpty { "listener" }
        if (base.length < 3) base += "_user"
        var u = base; var n = 2
        while (find(u) != null) { u = "${base}_$n"; n++ }
        val id = UUID.randomUUID().toString().replace("-", "")
        val d = JSONObject().put("id", id).put("username", u)
            .put("name", meta.optString("name").ifEmpty { u }).put("email", meta.optString("email"))
            .put("avatar", "").put("pw", meta.opt("pw") ?: JSONObject.NULL)
            .put("created", meta.optLong("created", System.currentTimeMillis() / 1000))
            .put("last_login", 0).put("schema", 1).put("cloud", JSONObject().put("linked", false))
        val dir = File(root, id).apply { mkdirs() }
        files["config.json"]?.let { File(dir, "config.json").writeBytes(it) }
        files["stats.json"]?.let { File(dir, "stats.json").writeBytes(it) }
        data.getJSONArray("accounts").put(d)
        save()
        return Account(d)
    }
}
