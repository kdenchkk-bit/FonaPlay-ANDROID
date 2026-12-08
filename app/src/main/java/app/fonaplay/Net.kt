package app.fonaplay

import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class HttpEx(val code: Int, msg: String) : IOException(msg)

object Net {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun run(b: Request.Builder, h: Map<String, String>): String {
        b.header("User-Agent", UA)
        h.forEach { (k, v) -> b.header(k, v) }
        client.newCall(b.build()).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw HttpEx(r.code, "HTTP ${r.code}")
            return body
        }
    }

    fun get(url: String, h: Map<String, String> = emptyMap()): String = run(Request.Builder().url(url), h)

    fun post(url: String, form: Map<String, String>, h: Map<String, String> = emptyMap()): String {
        val fb = FormBody.Builder()
        form.forEach { (k, v) -> fb.add(k, v) }
        return run(Request.Builder().url(url).post(fb.build()), h)
    }
}
