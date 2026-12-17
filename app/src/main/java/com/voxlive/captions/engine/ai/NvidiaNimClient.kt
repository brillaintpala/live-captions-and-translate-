package com.voxlive.captions.engine.ai

import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.engine.youtube.SubtitleCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Free NVIDIA NIM REST client (uses user's free `nvapi-...` key from build.nvidia.com/settings —
 * NO credit card required, ~40 RPM free tier):
 * 1) **MagpieTTS Multilingual v2607** HTTP REST endpoint (12 languages, 5 natural studio voices)
 * 2) **OpenAI-compatible Chat Completions** (`meta/llama-3.3-70b-instruct` / `nvidia/nemotron-*`)
 *    for deep lecture vs. non-lecture transcript classification!
 */
object NvidiaNimClient {

    private const val MAGPIE_URL =
        "https://877104f7-e885-42b9-8de8-f6e4c6303969.invocation.api.nvcf.nvidia.com/v1/audio/synthesize"
    private const val CHAT_URL = "https://integrate.api.nvidia.com/v1/chat/completions"

    val magpieVoices = listOf(
        "Magpie-Multilingual.EN-US.Aria" to "Aria (Natural Female)",
        "Magpie-Multilingual.EN-US.Jason" to "Jason (Clear Male)",
        "Magpie-Multilingual.EN-US.Leo" to "Leo (Warm Male)",
        "Magpie-Multilingual.EN-US.Sofia" to "Sofia (Studio Female)",
        "Magpie-Multilingual.EN-US.JohnVanStan" to "John (Lecture Male)"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun mapMagpieLang(code: String): String = when (LanguageCatalog.baseLangCode(code)) {
        "en" -> "en-US"
        "hi" -> "hi-IN"
        "es" -> "es-US"
        "fr" -> "fr-FR"
        "de" -> "de-DE"
        "it" -> "it-IT"
        "ja" -> "ja-JP"
        "ko" -> "ko-KR"
        "pt" -> "pt-BR"
        "ar" -> "ar-XA"
        "vi" -> "vi-VN"
        "zh" -> "zh-CN"
        else -> "en-US"
    }

    /**
     * Synthesizes expressive studio speech using NVIDIA MagpieTTS Multilingual v2607 over HTTPS.
     */
    suspend fun synthesizeMagpieTts(
        apiKey: String,
        text: String,
        languageCode: String,
        voice: String,
        outWavFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Add free NVIDIA API key from build.nvidia.com"))
        val cleanText = text.trim().take(1900)
        if (cleanText.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Empty text"))

        val bcp = mapMagpieLang(languageCode)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("text", cleanText)
            .addFormDataPart("language", bcp)
            .addFormDataPart("voice", voice.ifBlank { "Magpie-Multilingual.EN-US.Aria" })
            .addFormDataPart("encoding", "LINEAR_PCM")
            .addFormDataPart("sample_rate_hz", "22050")
            .build()

        val req = Request.Builder()
            .url(MAGPIE_URL)
            .header("Authorization", "Bearer $key")
            .post(body)
            .build()

        runCatching {
            var attempt = 0
            while (true) {
                attempt++
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 429 && attempt < 2) {
                        delay(1200L)
                    } else if (!resp.isSuccessful) {
                        val err = resp.body?.string()?.take(200).orEmpty()
                        error("NVIDIA Magpie HTTP ${resp.code}: $err")
                    } else {
                        val bytes = resp.body?.bytes() ?: error("Empty WAV response")
                        if (bytes.size < 100) error("Invalid WAV payload (${bytes.size} B)")
                        outWavFile.parentFile?.mkdirs()
                        outWavFile.writeBytes(bytes)
                        return@runCatching outWavFile
                    }
                }
            }
            @Suppress("UNREACHABLE_CODE")
            outWavFile
        }
    }

    /**
     * Quick API key verification call against NVIDIA NIM free tier.
     */
    suspend fun testKey(apiKey: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) return@withContext Result.failure(IllegalArgumentException("API key is empty"))
        val payload = JSONObject().apply {
            put("model", model.ifBlank { "meta/llama-3.3-70b-instruct" })
            put("max_tokens", 12)
            put("temperature", 0.0)
            put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Reply OK")))
        }
        val req = Request.Builder()
            .url(CHAT_URL)
            .header("Authorization", "Bearer $key")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                val txt = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${txt.take(180)}")
                val reply = JSONObject(txt)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .optString("content", "OK")
                    .trim()
                "Connected ($model): $reply"
            }
        }
    }

    /**
     * Uses NVIDIA NIM LLM (e.g. Llama 3.3 70B / Nemotron) to analyze a timestamped lecture transcript
     * in chunks and extract ONLY non-lecture segments (greetings, homework checks, banter, waiting,
     * audio/mic tests, sponsors, subscribe reminders, off-topic jokes).
     */
    suspend fun analyzeLectureSegments(
        apiKey: String,
        model: String,
        cues: List<SubtitleCue>,
        sensitivity: Float,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<List<CutSegment>> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Missing NVIDIA API key"))
        if (cues.isEmpty()) return@withContext Result.success(emptyList())

        runCatching {
            val chunkSize = 180
            val chunks = cues.chunked(chunkSize)
            val allCuts = mutableListOf<CutSegment>()
            val strictness = when {
                sensitivity >= 0.72f -> "aggressive (also remove mild tangents, long stories, housekeeping)"
                sensitivity <= 0.35f -> "conservative (only remove clear small talk, greetings, ads, audio checks)"
                else -> "balanced (remove greetings, 'how are you', 'did you do homework', attendance, audio/screen checks, waiting, off-topic jokes, ads/promos, subscribe reminders)"
            }

            chunks.forEachIndexed { idx, chunk ->
                onProgress(idx.toFloat() / chunks.size, "NVIDIA AI scanning part ${idx + 1}/${chunks.size}…")
                val transcript = buildString {
                    chunk.forEach { c ->
                        val s = String.format(Locale.US, "%.1f", c.startMs / 1000.0)
                        val e = String.format(Locale.US, "%.1f", c.endMs / 1000.0)
                        appendLine("[$s-$e] ${c.text}")
                    }
                }
                val sysPrompt = """
                    You are an expert lecture editor. Given timestamped transcript lines `[startSec-endSec] text`,
                    identify ONLY NON-LECTURE segments to skip so a student gets pure one-shot lecture content.
                    Mode: $strictness.
                    Non-lecture includes: greetings ("how are you", "good morning"), asking "did you do homework/revision",
                    attendance/roll call, waiting for students, mic/audio/screen checks, off-topic chitchat/jokes,
                    channel promos, like/subscribe/share reminders, sponsors, dead-air banter, personal announcements.
                    NEVER cut actual teaching, definitions, concepts, derivations, examples, formulas, code, exam tips,
                    or content-related Q&A.
                    Reply ONLY with a JSON array (no markdown fences):
                    [{"start": 0.0, "end": 42.5, "category": "greeting|chitchat|homework|setup|promo|offtopic", "label": "Short title", "reason": "Brief reason"}]
                    Return [] if the entire chunk is lecture content.
                """.trimIndent()

                val payload = JSONObject().apply {
                    put("model", model.ifBlank { "meta/llama-3.3-70b-instruct" })
                    put("temperature", 0.1)
                    put("max_tokens", 1400)
                    put("messages", JSONArray()
                        .put(JSONObject().put("role", "system").put("content", sysPrompt))
                        .put(JSONObject().put("role", "user").put("content", transcript))
                    )
                }

                val req = Request.Builder()
                    .url(CHAT_URL)
                    .header("Authorization", "Bearer $key")
                    .header("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("NVIDIA NIM HTTP ${resp.code}: ${raw.take(180)}")
                    val content = JSONObject(raw)
                        .getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .optString("content", "[]")
                    allCuts += parseCutArray(content, "NVIDIA AI", idx)
                }
            }
            onProgress(1f, "AI scan complete")
            allCuts
        }
    }

    internal fun parseCutArray(rawText: String, source: String, chunkIdx: Int): List<CutSegment> {
        val start = rawText.indexOf('[')
        val end = rawText.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        return runCatching {
            val arr = JSONArray(rawText.substring(start, end + 1))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val sMs = (o.optDouble("start", -1.0) * 1000.0).toLong()
                    val eMs = (o.optDouble("end", -1.0) * 1000.0).toLong()
                    if (sMs >= 0L && eMs > sMs + 1500L) {
                        val cat = o.optString("category", "chitchat")
                        add(
                            CutSegment(
                                id = "nv_${chunkIdx}_${i}_${sMs}",
                                startMs = sMs,
                                endMs = eMs,
                                category = cat,
                                label = o.optString("label", cat.replaceFirstChar { it.uppercase() }),
                                reason = o.optString("reason", "Detected non-lecture segment"),
                                source = source,
                                isCut = true
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
