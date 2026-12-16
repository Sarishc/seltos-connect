package com.sarish.seltosconnect.ai

import android.content.Context
import com.sarish.seltosconnect.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class Part {
    data class Text(val text: String) : Part()
    /** Base64 data, e.g. image/jpeg or audio/aac */
    data class Inline(val mimeType: String, val base64: String) : Part()
    /** A file uploaded with [GeminiClient.uploadFile], e.g. the owner's manual PDF */
    data class FileRef(val mimeType: String, val uri: String) : Part()
}

data class Turn(val role: String, val parts: List<Part>)   // role: "user" or "model"

class AiException(msg: String) : Exception(msg)

/** User-editable AI settings. The API key lives only on this phone. */
object AiSettings {
    const val DEFAULT_MODEL = "gemini-3.8-flash"

    fun apiKey(c: Context) = Store.str(c, "ai_key")
    fun model(c: Context) = Store.str(c, "ai_model", DEFAULT_MODEL).ifBlank { DEFAULT_MODEL }
    fun dailyCap(c: Context) = Store.str(c, "ai_cap", "60").toIntOrNull() ?: 60

    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    fun callsToday(c: Context): Int =
        if (Store.str(c, "ai_calls_day") == today()) Store.str(c, "ai_calls", "0").toIntOrNull() ?: 0 else 0

    fun countCall(c: Context) {
        val n = callsToday(c)
        if (n >= dailyCap(c)) throw AiException("Daily AI limit of ${dailyCap(c)} requests reached. Change it in AI settings.")
        Store.setStr(c, "ai_calls_day", today())
        Store.setStr(c, "ai_calls", (n + 1).toString())
    }

    // Owner's manual uploaded to the Gemini Files API (files expire after ~48 h)
    fun manualUri(c: Context): String? {
        val uri = Store.str(c, "manual_uri")
        val exp = Store.str(c, "manual_exp", "0").toLongOrNull() ?: 0
        return if (uri.isNotBlank() && System.currentTimeMillis() < exp) uri else null
    }

    /** Manual URI, re-uploading the saved PDF if Google's copy has expired. Null if no manual. */
    suspend fun ensureManual(c: Context): String? {
        manualUri(c)?.let { return it }
        val f = java.io.File(c.filesDir, "manual.pdf")
        if (!f.exists() || apiKey(c).isBlank()) return null
        return try {
            val bytes = withContext(Dispatchers.IO) { f.readBytes() }
            val uri = GeminiClient.uploadFile(c, bytes, "application/pdf", "Seltos owner's manual")
            Store.setStr(c, "manual_uri", uri)
            Store.setStr(c, "manual_exp", (System.currentTimeMillis() + 46 * 3600_000L).toString())
            uri
        } catch (_: Exception) { null }
    }
}

/**
 * Minimal Gemini API client over plain HTTPS (generateContent + Files API).
 * No SDK needed; the JSON is built with org.json.
 */
object GeminiClient {
    private const val GOOGLE = "https://generativelanguage.googleapis.com"

    /**
     * Test builds (BuildConfig.TEST_HOOKS) may point at a mock server on the phone itself (key "ai_base");
     * any other address is ignored, so the API key can only ever go to Google or to this device.
     */
    private fun base(c: Context): String {
        if (!com.sarish.seltosconnect.BuildConfig.TEST_HOOKS) return GOOGLE
        return Store.str(c, "ai_base").trim().trimEnd('/').takeIf { isLocalAddress(it) } ?: GOOGLE
    }

    /** True for http(s) URLs whose host is this device (127.0.0.1 / localhost) or the emulator's host (10.0.2.2). */
    fun isLocalAddress(url: String): Boolean {
        val host = try { java.net.URI(url).host } catch (_: Exception) { null } ?: return false
        val scheme = url.substringBefore("://").lowercase()
        return (scheme == "http" || scheme == "https") && host in setOf("127.0.0.1", "localhost", "10.0.2.2")
    }

    suspend fun generate(
        c: Context,
        system: String,
        turns: List<Turn>,
        json: Boolean = false,
    ): String = withContext(Dispatchers.IO) {
        val key = AiSettings.apiKey(c)
        if (key.isBlank()) throw AiException("Add your Gemini API key in AI → Settings first.")
        AiSettings.countCall(c)

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", JSONArray().also { arr -> turns.forEach { arr.put(turnJson(it)) } })
        val gen = JSONObject()
        if (json) gen.put("responseMimeType", "application/json")
        // Gemini 3 and later think at "medium" by default, which makes answers slow (over a minute at busy
        // times). Car questions don't need deep reasoning, so ask for the lowest level these models accept.
        val model = AiSettings.model(c)
        if (model.startsWith("gemini-3") || model.startsWith("gemini-4")) gen.put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))
        if (gen.length() > 0) body.put("generationConfig", gen)

        val url = "${base(c)}/v1beta/models/$model:generateContent"
        val resp = JSONObject(post(url, key, body.toString()))

        resp.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotBlank() }?.let {
            throw AiException("The request was blocked ($it).")
        }
        val parts = resp.optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")
            ?: throw AiException("No answer from the model.")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            if (p.optBoolean("thought", false)) continue
            sb.append(p.optString("text", ""))
        }
        sb.toString().trim().ifEmpty { throw AiException("Empty answer from the model.") }
    }

    /** generate() + parse the reply as a JSON object. */
    suspend fun generateJson(c: Context, system: String, turns: List<Turn>): JSONObject {
        val raw = generate(c, system, turns, json = true)
        val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return try {
            if (cleaned.startsWith("[")) JSONObject().put("items", JSONArray(cleaned)) else JSONObject(cleaned)
        } catch (e: Exception) {
            throw AiException("Couldn't read the AI's answer. Try again.")
        }
    }

    /** Upload a file (e.g. the owner's manual PDF). Returns its file URI once it is ACTIVE. */
    suspend fun uploadFile(c: Context, bytes: ByteArray, mimeType: String, displayName: String): String =
        withContext(Dispatchers.IO) {
            val key = AiSettings.apiKey(c)
            if (key.isBlank()) throw AiException("Add your Gemini API key first.")

            // 1. Start a resumable upload
            val start = URL("${base(c)}/upload/v1beta/files").openConnection() as HttpURLConnection
            start.requestMethod = "POST"
            start.doOutput = true
            start.setRequestProperty("x-goog-api-key", key)
            start.setRequestProperty("X-Goog-Upload-Protocol", "resumable")
            start.setRequestProperty("X-Goog-Upload-Command", "start")
            start.setRequestProperty("X-Goog-Upload-Header-Content-Length", bytes.size.toString())
            start.setRequestProperty("X-Goog-Upload-Header-Content-Type", mimeType)
            start.setRequestProperty("Content-Type", "application/json")
            start.outputStream.use {
                it.write(JSONObject().put("file", JSONObject().put("display_name", displayName)).toString().toByteArray())
            }
            if (start.responseCode !in 200..299) throw AiException(errorText(start))
            val uploadUrl = start.getHeaderField("x-goog-upload-url") ?: throw AiException("Upload was refused.")

            // 2. Send the bytes and finalize
            val up = URL(uploadUrl).openConnection() as HttpURLConnection
            up.requestMethod = "POST"
            up.doOutput = true
            up.setFixedLengthStreamingMode(bytes.size)
            up.setRequestProperty("X-Goog-Upload-Offset", "0")
            up.setRequestProperty("X-Goog-Upload-Command", "upload, finalize")
            up.outputStream.use { it.write(bytes) }
            if (up.responseCode !in 200..299) throw AiException(errorText(up))
            val file = JSONObject(up.inputStream.bufferedReader().readText()).getJSONObject("file")
            val name = file.getString("name")
            var state = file.optString("state", "ACTIVE")
            var uri = file.getString("uri")

            // 3. Wait while Google processes the PDF
            var tries = 0
            while (state == "PROCESSING" && tries++ < 30) {
                delay(2000)
                val g = URL("${base(c)}/v1beta/$name").openConnection() as HttpURLConnection
                g.setRequestProperty("x-goog-api-key", key)
                val info = JSONObject(g.inputStream.bufferedReader().readText())
                state = info.optString("state", "ACTIVE")
                uri = info.optString("uri", uri)
            }
            if (state == "FAILED") throw AiException("Google couldn't process that file.")
            uri
        }

    private fun turnJson(t: Turn): JSONObject {
        val parts = JSONArray()
        t.parts.forEach { p ->
            parts.put(
                when (p) {
                    is Part.Text -> JSONObject().put("text", p.text)
                    is Part.Inline -> JSONObject().put("inlineData", JSONObject().put("mimeType", p.mimeType).put("data", p.base64))
                    is Part.FileRef -> JSONObject().put("fileData", JSONObject().put("mimeType", p.mimeType).put("fileUri", p.uri))
                }
            )
        }
        return JSONObject().put("role", t.role).put("parts", parts)
    }

    /**
     * Google answers 503 ("high demand") and other 5xx errors at busy times, and sometimes doesn't answer
     * at all. Both usually clear quickly, so a 5xx is tried twice more (after 3 s, then 8 s) and a request
     * with no reply within 60 s is tried once more, before the error is shown. Runs on Dispatchers.IO.
     */
    private fun post(url: String, key: String, body: String): String {
        val waits = longArrayOf(3_000, 8_000)
        var attempt = 0
        var timeouts = 0
        while (true) {
            try {
                return postOnce(url, key, body)
            } catch (e: TransientError) {
                if (e.timeout) {
                    if (++timeouts > 1) throw AiException("Gemini didn't answer in time. It may be busy; try again in a minute.")
                } else {
                    if (attempt >= waits.size) throw AiException(e.message ?: "Gemini is busy. Try again in a minute.")
                    Thread.sleep(waits[attempt++])
                }
            }
        }
    }

    private class TransientError(msg: String, val timeout: Boolean = false) : Exception(msg)

    private fun postOnce(url: String, key: String, body: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("x-goog-api-key", key)
        try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            if (code in 500..599) throw TransientError(errorText(conn))
            if (code !in 200..299) throw AiException(errorText(conn))
            return conn.inputStream.bufferedReader().readText()
        } catch (e: java.net.SocketTimeoutException) {
            throw TransientError("timeout", timeout = true)
        } catch (e: IOException) {
            throw AiException("Network error: ${e.message ?: "check your internet connection"}")
        } finally {
            conn.disconnect()
        }
    }

    private fun errorText(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val msg = try {
            JSONObject(conn.errorStream?.bufferedReader()?.readText() ?: "{}").optJSONObject("error")?.optString("message")
        } catch (_: Exception) { null }
        return when (code) {
            400 -> "Gemini rejected the request: ${msg ?: "bad request"}"
            401, 403 -> "Your Gemini API key was refused. Check it in AI → Settings."
            404 -> "Model not found (${AiSettings.DEFAULT_MODEL} or your setting). Check the model name in AI → Settings."
            429 -> "Gemini rate limit or quota reached. Try again in a minute."
            else -> "Gemini error $code${msg?.let { ": $it" } ?: ""}"
        }
    }
}
