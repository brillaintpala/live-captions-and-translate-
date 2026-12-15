package com.voxlive.captions.engine.translation

import com.voxlive.captions.data.model.LanguageCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TranslationResult(
    val text: String,
    val detectedLang: String = "",
    val engine: String = "",
    val latencyMs: Long = 0L,
    val error: String? = null
)

class OnlineTranslator {

    suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        customLibreUrl: String = "",
        customLibreApiKey: String = ""
    ): TranslationResult = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext TranslationResult("")

        val startMs = System.currentTimeMillis()
        val src = LanguageCatalog.baseLangCode(sourceLang)
        val tgt = LanguageCatalog.baseLangCode(targetLang)
        if (src != LanguageCatalog.AUTO_DETECT_CODE && src == tgt) {
            return@withContext TranslationResult(clean, src, "Same", 0L)
        }

        // Prefer user's custom self-hosted LibreTranslate instance if configured
        val libreUrl = customLibreUrl.trim().trimEnd('/')
        if (libreUrl.isNotEmpty() && libreUrl.startsWith("https://")) {
            val libreResult = callLibreTranslate(libreUrl, customLibreApiKey, clean, src, tgt)
            if (libreResult.error == null && libreResult.text.isNotBlank()) {
                return@withContext libreResult.copy(latencyMs = System.currentTimeMillis() - startMs)
            }
        }

        // Default free zero-key fallback: MyMemory HTTPS API
        val myMemory = callMyMemory(clean, src, tgt)
        myMemory.copy(latencyMs = System.currentTimeMillis() - startMs)
    }

    private fun callLibreTranslate(
        baseUrl: String,
        apiKey: String,
        text: String,
        src: String,
        tgt: String
    ): TranslationResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$baseUrl/translate")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3500
                readTimeout = 4500
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }
            val payload = JSONObject().apply {
                put("q", text)
                put("source", if (src == LanguageCatalog.AUTO_DETECT_CODE) "auto" else src)
                put("target", tgt)
                put("format", "text")
                if (apiKey.isNotBlank()) put("api_key", apiKey.trim())
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload.toString())
                it.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                TranslationResult("", error = "LibreTranslate HTTP $code")
            } else {
                parseLibreTranslateJson(body)
            }
        } catch (e: Exception) {
            TranslationResult("", error = e.message ?: "LibreTranslate error")
        } finally {
            conn?.disconnect()
        }
    }

    private fun callMyMemory(
        text: String,
        src: String,
        tgt: String
    ): TranslationResult {
        var conn: HttpURLConnection? = null
        return try {
            val q = URLEncoder.encode(text, "UTF-8")
            val from = if (src == LanguageCatalog.AUTO_DETECT_CODE) "autodetect" else src
            val pair = URLEncoder.encode("$from|$tgt", "UTF-8")
            val url = URL("https://api.mymemory.translated.net/get?q=$q&langpair=$pair")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 4500
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "VoxLiveAndroid/1.0")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                TranslationResult("", error = "Online HTTP $code")
            } else {
                parseMyMemoryJson(body)
            }
        } catch (e: Exception) {
            TranslationResult("", error = e.message ?: "Network unavailable")
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        fun parseMyMemoryJson(body: String): TranslationResult {
            return runCatching {
                val obj = JSONObject(body)
                val status = obj.optInt("responseStatus", 200)
                val responseData = obj.optJSONObject("responseData")
                val translated = responseData?.optString("translatedText", "").orEmpty()
                val detected = responseData?.optString("detectedLanguage", "").orEmpty()
                if (status != 200 || translated.isBlank()) {
                    val details = obj.optString("responseDetails", "Translation unavailable")
                    TranslationResult("", error = details)
                } else {
                    TranslationResult(
                        text = decodeBasicEntities(translated),
                        detectedLang = detected.takeIf { it.isNotBlank() && it != "und" }.orEmpty(),
                        engine = "MyMemory"
                    )
                }
            }.getOrElse {
                TranslationResult("", error = "Invalid translation response")
            }
        }

        fun parseLibreTranslateJson(body: String): TranslationResult {
            return runCatching {
                val obj = JSONObject(body)
                val translated = obj.optString("translatedText", "")
                val detected = obj.optJSONObject("detectedLanguage")?.optString("language", "").orEmpty()
                if (translated.isBlank()) {
                    TranslationResult("", error = obj.optString("error", "Empty response"))
                } else {
                    TranslationResult(
                        text = translated,
                        detectedLang = detected,
                        engine = "LibreTranslate"
                    )
                }
            }.getOrElse {
                TranslationResult("", error = "Invalid LibreTranslate response")
            }
        }

        private fun decodeBasicEntities(input: String): String {
            return input
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
        }
    }
}
