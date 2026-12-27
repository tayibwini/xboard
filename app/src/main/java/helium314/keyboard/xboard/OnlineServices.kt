// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import helium314.keyboard.latin.BuildConfig
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Preferences of the online features. Both features are off until the user enables them. */
object OnlinePrefs {
    const val GIF_ENABLED = "xboard_gif_enabled"
    const val KLIPY_KEY = "xboard_klipy_api_key"
    const val TRANSLATE_ENABLED = "xboard_translate_enabled"
    const val TRANSLATE_URL = "xboard_translate_url"
    const val TRANSLATE_KEY = "xboard_translate_api_key"
    const val TRANSLATE_TARGET = "xboard_translate_target"

    /** never written to backup files */
    val SECRETS = setOf(KLIPY_KEY, TRANSLATE_KEY)

    const val DEFAULT_TRANSLATE_URL = "https://libretranslate.com"
    const val DEFAULT_TRANSLATE_TARGET = "en"

    /** a key entered in the settings has priority over the one built into the app */
    fun klipyKey(prefs: SharedPreferences): String =
        prefs.getString(KLIPY_KEY, "").orEmpty().trim().ifEmpty { BuildConfig.KLIPY_API_KEY }

    fun translateUrl(prefs: SharedPreferences): String =
        prefs.getString(TRANSLATE_URL, "").orEmpty().trim().trimEnd('/').ifEmpty { DEFAULT_TRANSLATE_URL }
}

class Gif(val title: String, val previewUrl: String, val sendUrl: String)

class HttpException(val code: Int) : IOException("HTTP $code")

/** Small blocking HTTP helper, must not be called on the main thread. */
private object Http {
    private const val TIMEOUT = 10_000

    fun request(url: String, maxBytes: Int, jsonBody: String? = null): ByteArray {
        if (!url.startsWith("https://")) throw IOException("only https is allowed")
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT
            connection.readTimeout = TIMEOUT
            if (jsonBody != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(jsonBody.toByteArray()) }
            }
            val code = connection.responseCode
            if (code !in 200..299) throw HttpException(code)
            return connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > maxBytes) throw IOException("response too large")
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }
}

object GifService {
    private const val API = "https://api.klipy.com/api/v1/"
    private const val MAX_JSON = 4 * 1024 * 1024
    private const val MAX_GIF = 15 * 1024 * 1024
    private const val MAX_FILE_AGE = 24 * 60 * 60 * 1000L
    private val previewSizes = listOf("sm", "xs", "md", "hd")
    private val sendSizes = listOf("md", "hd", "sm", "xs")

    /** trending GIFs if [query] is blank */
    fun search(key: String, query: String): List<Gif> {
        val path = if (query.isBlank()) "trending" else "search"
        val uri = Uri.parse(API + Uri.encode(key) + "/gifs/" + path).buildUpon()
            .appendQueryParameter("per_page", "24")
            .appendQueryParameter("rating", "pg")
        if (query.isNotBlank()) uri.appendQueryParameter("q", query.trim())
        return parse(String(Http.request(uri.build().toString(), MAX_JSON)))
    }

    fun parse(json: String): List<Gif> {
        val items = JSONObject(json).optJSONObject("data")?.optJSONArray("data") ?: return emptyList()
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            // entries without files (e.g. ads) are skipped
            val files = item.optJSONObject("file") ?: item.optJSONObject("files") ?: return@mapNotNull null
            val send = gifUrl(files, sendSizes) ?: return@mapNotNull null
            Gif(item.optString("title"), gifUrl(files, previewSizes) ?: send, send)
        }
    }

    private fun gifUrl(files: JSONObject, sizes: List<String>): String? {
        val candidates = sizes.mapNotNull { files.optJSONObject(it)?.optJSONObject("gif") } + listOfNotNull(files.optJSONObject("gif"))
        return candidates.map { it.optString("url") }.firstOrNull { it.startsWith("https://") }
    }

    fun loadPreview(gif: Gif): ByteArray = Http.request(gif.previewUrl, MAX_GIF)

    /** downloads the GIF to the folder shared by ClipboardContentProvider and returns the file */
    fun download(context: Context, gif: Gif): File {
        val dir = File(context.cacheDir, "gif")
        dir.mkdirs()
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { if (now - it.lastModified() > MAX_FILE_AGE) it.delete() }
        val file = File(dir, "$now.gif")
        file.writeBytes(Http.request(gif.sendUrl, MAX_GIF))
        return file
    }
}

object TranslateService {
    private const val MAX_JSON = 1024 * 1024

    /** LibreTranslate API, source language is detected by the server */
    fun translate(serverUrl: String, key: String, text: String, target: String): String {
        val body = JSONObject()
            .put("q", text)
            .put("source", "auto")
            .put("target", target)
            .put("format", "text")
        if (key.isNotBlank()) body.put("api_key", key.trim())
        val response = String(Http.request("$serverUrl/translate", MAX_JSON, body.toString()))
        val result = JSONObject(response).optString("translatedText")
        if (result.isEmpty()) throw IOException("empty translation")
        return result
    }
}
