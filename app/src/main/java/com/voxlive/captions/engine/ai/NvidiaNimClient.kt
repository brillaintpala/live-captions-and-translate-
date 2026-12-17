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
 * 1) **MagpieTTS Multilingual** HTTP REST endpoint (12 languages, dynamic `/v1/audio/list_voices` lookup)
 * 2) **OpenAI-compatible Chat Completions** with automatic EOL migration & live fallback ladder
 *    (replaces retired `meta/llama-3.3-70b-instruct` which reached HTTP 410 EOL on 2026-08-26).
 */
object NvidiaNimClient {

    private const val MAGPIE_BASE =
        "https://877104f7-e885-42b9-8de8-f6e4c6303969.invocation.api.nvcf.nvidia.com"
    private const val MAGPIE_URL = "$MAGPIE_BASE/v1/audio/synthesize"
    private const val MAGPIE_VOICES_URL = "$MAGPIE_BASE/v1/audio/list_voices"
    private const val CHAT_URL = "https://integrate.api.nvidia.com/v1/chat/completions"
    private const val MODELS_URL = "https://integrate.api.nvidia.com/v1/models"

    const val DEFAULT_MODEL = "nvidia/nemotron-3.5-lightning-30b-a3b"

    /**
     * Ordered live free-tier fallback ladder (verified late 2026). If NVIDIA retires or overloads
     * one model (HTTP 410 / 404 / 503), requests automatically fall back to the next live model.
     */
    val LIVE_MODEL_FALLBACKS = listOf(
        "nvidia/nemotron-3.5-lightning-30b-a3b",
        "nvidia/nemotron-3-super-120b-a12b",
        "nvidia/nemotron-3-ultra-550b-a55b",
        "nvidia/llama-3.3-nemotron-super-49b-v1.5",
        "nvidia/nemotron-3-nano-30b-a3b"
    )

    val magpieVoices = listOf(
        "Aria" to "Aria (Natural Female)",
        "Jason" to "Jason (Clear Male)",
        "Leo" to "Leo (Warm Male)",
        "Mia" to "Mia (Crisp Female)",
        "Ray" to "Ray (Narrator Male)",
        "Sofia" to "Sofia (Studio Female)"
    )

    @Volatile
    private var cachedVoices: List<String> = emptyList()

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * Auto-migrates retired / end-of-life NVIDIA model slugs (such as `meta/llama-3.3-70b-instruct`
     * which returned HTTP 410 Gone after 2026-08-26) to the current live default.
     */
    fun sanitizeModelId(raw: String?): String {
        val id = raw?.trim().orEmpty()
        if (id.isEmpty()) return DEFAULT_MODEL
        val lower = id.lowercase(Locale.ROOT)
        val isEol = lower.startsWith("meta/llama-3.1-") ||
            lower.startsWith("meta/llama-3.2-1b") ||
            lower.startsWith("meta/llama-3.2-3b") ||
            lower.startsWith("meta/llama-3.3-") ||
            lower.startsWith("meta/llama-4-") ||
            lower == "meta/llama3-70b-instruct" ||
            lower == "meta/llama3-8b-instruct"
        return if (isEol) DEFAULT_MODEL else id
    }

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
        "ar" -> "ar-AR"
        "vi" -> "vi-VN"
        "zh" -> "zh-CN"
        else -> "en-US"
    }

    /**
     * Picks the best valid MagpieTTS voice identifier matching both the target locale and user's
     * preferred speaker name (handles legacy `Magpie-Multilingual.EN-US.Aria` or short `"Aria"`).
     */
    fun resolveVoiceForLocale(
        preferredSpeaker: String,
        targetLangCode: String,
        availableVoices: List<String> = emptyList()
    ): String {
        val bcp = mapMagpieLang(targetLangCode)
        val localeUpper = bcp.uppercase(Locale.ROOT)
        val cleanSpeaker = preferredSpeaker
            .substringAfterLast('.')
            .replace("JohnVanStan", "Ray", ignoreCase = true)
            .ifBlank { "Aria" }

        if (availableVoices.isNotEmpty()) {
            // 1) Exact match for speaker in target locale (base voice without emotion suffix)
            val forLocale = availableVoices.filter { v ->
                val up = v.uppercase(Locale.ROOT)
                up.contains(".$localeUpper.") && v.count { it == '.' } == 2
            }
            val exact = forLocale.firstOrNull { it.endsWith(".$cleanSpeaker", ignoreCase = true) }
            if (exact != null) return exact
            // 2) Any base voice in target locale (handles locales like HI-IN / VI-VN / PT-BR with specific speakers)
            if (forLocale.isNotEmpty()) return forLocale.first()
            // 3) Fallback to matching speaker in EN-US or any available base voice
            val altExact = availableVoices.firstOrNull {
                it.count { ch -> ch == '.' } == 2 && it.endsWith(".$cleanSpeaker", ignoreCase = true)
            }
            if (altExact != null) return altExact
            return availableVoices.first()
        }

        // Known built-in safe defaults when /list_voices hasn't been fetched yet
        val defaultSpeakerForLocale = when (localeUpper) {
            "HI-IN" -> if (cleanSpeaker.equals("Sofia", true) || cleanSpeaker.equals("Leo", true)) cleanSpeaker else "Leo"
            "ES-US" -> "Diego"
            "FR-FR" -> "Louise"
            "VI-VN" -> "Long"
            "PT-BR" -> "Diego"
            "ZH-CN" -> if (cleanSpeaker.equals("Mia", true) || cleanSpeaker.equals("Aria", true)) cleanSpeaker else "Mia"
            "JA-JP" -> if (cleanSpeaker.equals("Ray", true) || cleanSpeaker.equals("Aria", true)) cleanSpeaker else "Aria"
            "KO-KR" -> if (cleanSpeaker.equals("Ray", true) || cleanSpeaker.equals("Aria", true)) cleanSpeaker else "Aria"
            "AR-AR" -> if (cleanSpeaker.equals("Ray", true) || cleanSpeaker.equals("Jason", true)) cleanSpeaker else "Ray"
            "DE-DE" -> cleanSpeaker.takeIf { it in listOf("Aria", "Jason", "Leo", "Mia", "Ray") } ?: "Leo"
            else -> cleanSpeaker.takeIf { it in listOf("Aria", "Jason", "Leo", "Mia", "Ray", "Sofia") } ?: "Aria"
        }
        return "Magpie-Multilingual.$localeUpper.$defaultSpeakerForLocale"
    }

    /**
     * Fetches live MagpieTTS voice catalog from NVIDIA NVCF so voice names never go stale.
     */
    suspend fun fetchMagpieVoices(apiKey: String, forceRefresh: Boolean = false): Result<List<String>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh && cachedVoices.isNotEmpty()) return@withContext Result.success(cachedVoices)
            val key = apiKey.trim()
            if (key.isEmpty()) return@withContext Result.failure(IllegalArgumentException("API key is empty"))
            val req = Request.Builder()
                .url(MAGPIE_VOICES_URL)
                .header("Authorization", "Bearer $key")
                .get()
                .build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error(formatHttpError("MagpieTTS voices", resp.code, raw))
                    val parsed = parseMagpieVoicesJson(raw)
                    if (parsed.isNotEmpty()) cachedVoices = parsed
                    parsed
                }
            }
        }

    internal fun parseMagpieVoicesJson(raw: String): List<String> = runCatching {
        val obj = JSONObject(raw)
        val out = linkedSetOf<String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = obj.optJSONObject(k)?.optJSONArray("voices") ?: continue
            for (i in 0 until arr.length()) {
                val v = arr.optString(i)
                if (v.isNotBlank()) out.add(v)
            }
        }
        out.toList()
    }.getOrDefault(emptyList())

    /**
     * Fetches live chat/LLM model IDs from NVIDIA NIM `/v1/models` so users never get stuck on EOL models.
     */
    suspend fun fetchLiveModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Add free NVIDIA API key first"))
        val req = Request.Builder()
            .url(MODELS_URL)
            .header("Authorization", "Bearer $key")
            .get()
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error(formatHttpError("NVIDIA models", resp.code, raw))
                val arr = JSONObject(raw).optJSONArray("data") ?: JSONArray()
                val ids = buildList {
                    for (i in 0 until arr.length()) {
                        val id = arr.optJSONObject(i)?.optString("id").orEmpty()
                        if (id.isNotBlank()) add(id)
                    }
                }
                // Prioritize fast live text/chat models at the top
                val priority = ids.filter { id ->
                    val l = id.lowercase(Locale.ROOT)
                    !l.contains("embed") && !l.contains("rerank") && !l.contains("guard") &&
                        !l.contains("parse") && !l.contains("ocr") && !l.contains("riva") &&
                        !l.contains("whisper") && !l.contains("parakeet") && !l.contains("magpie") &&
                        !l.contains("llama-3.3-70b-instruct") && !l.contains("llama-3.1-70b-instruct")
                }.sortedBy { id ->
                    val l = id.lowercase(Locale.ROOT)
                    when {
                        l == DEFAULT_MODEL -> 0
                        l.contains("nemotron-3.5-lightning") -> 1
                        l.contains("nemotron-3-super") -> 2
                        l.contains("nemotron-3-ultra") -> 3
                        l.contains("nemotron") -> 4
                        l.contains("glm-5") || l.contains("minimax") || l.contains("gpt-oss") -> 5
                        else -> 6
                    }
                }
                priority.take(40)
            }
        }
    }

    /**
     * Synthesizes expressive studio speech using NVIDIA MagpieTTS Multilingual over HTTPS.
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

        if (cachedVoices.isEmpty()) {
            fetchMagpieVoices(key)
        }
        val bcp = mapMagpieLang(languageCode)
        val resolvedVoice = resolveVoiceForLocale(voice, languageCode, cachedVoices)

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("text", cleanText)
            .addFormDataPart("language", bcp)
            .addFormDataPart("voice", resolvedVoice)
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
                    if ((resp.code == 429 || resp.code == 503) && attempt < 2) {
                        delay(1300L)
                    } else if (!resp.isSuccessful) {
                        val err = resp.body?.string()?.take(240).orEmpty()
                        error(formatHttpError("MagpieTTS ($resolvedVoice)", resp.code, err))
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
     * Quick verification call against NVIDIA NIM free tier with automatic fallback ladder if
     * the requested model has reached End of Life (HTTP 410), was removed (404), or is overloaded (503).
     * Returns `(workingModelId, statusMessage)` on success.
     */
    suspend fun testKey(apiKey: String, requestedModel: String): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val key = apiKey.trim()
            if (key.isEmpty()) return@withContext Result.failure(IllegalArgumentException("API key is empty"))
            val candidates = (listOf(sanitizeModelId(requestedModel)) + LIVE_MODEL_FALLBACKS).distinct()
            var lastErr = "No reachable NVIDIA NIM model"
            for (model in candidates) {
                val payload = JSONObject().apply {
                    put("model", model)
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
                try {
                    client.newCall(req).execute().use { resp ->
                        val txt = resp.body?.string().orEmpty()
                        if (resp.isSuccessful) {
                            val reply = JSONObject(txt)
                                .getJSONArray("choices")
                                .getJSONObject(0)
                                .getJSONObject("message")
                                .optString("content", "OK")
                                .trim()
                            return@withContext Result.success(model to "Connected ($model): $reply")
                        }
                        lastErr = formatHttpError(model, resp.code, txt)
                        if (resp.code == 401 || resp.code == 403) {
                            return@withContext Result.failure(IllegalStateException(lastErr))
                        }
                        // 410 EOL / 404 removed / 503 overloaded -> try next model in fallback ladder
                    }
                } catch (e: Exception) {
                    lastErr = e.message ?: "Network error"
                }
            }
            Result.failure(IllegalStateException(lastErr))
        }

    /**
     * Uses NVIDIA NIM LLM with automatic EOL fallback ladder to analyze a timestamped lecture transcript
     * and extract ONLY non-lecture segments.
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
            val candidates = (listOf(sanitizeModelId(model)) + LIVE_MODEL_FALLBACKS).distinct()
            var activeModel = candidates.first()
            val chunkSize = 180
            val chunks = cues.chunked(chunkSize)
            val allCuts = mutableListOf<CutSegment>()
            val strictness = when {
                sensitivity >= 0.72f -> "aggressive (also remove mild tangents, long stories, housekeeping)"
                sensitivity <= 0.35f -> "conservative (only remove clear small talk, greetings, ads, audio checks)"
                else -> "balanced (remove greetings, 'how are you', 'did you do homework', attendance, audio/screen checks, waiting, off-topic jokes, ads/promos, subscribe reminders)"
            }

            chunks.forEachIndexed { idx, chunk ->
                onProgress(idx.toFloat() / chunks.size, "NVIDIA AI scanning part ${idx + 1}/${chunks.size} ($activeModel)…")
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

                var chunkOk = false
                var lastErr = ""
                val tryList = (listOf(activeModel) + candidates).distinct()
                for (candidate in tryList) {
                    val payload = JSONObject().apply {
                        put("model", candidate)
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
                        if (resp.isSuccessful) {
                            activeModel = candidate
                            val content = JSONObject(raw)
                                .getJSONArray("choices")
                                .getJSONObject(0)
                                .getJSONObject("message")
                                .optString("content", "[]")
                            allCuts += parseCutArray(content, "NVIDIA AI", idx)
                            chunkOk = true
                        } else {
                            lastErr = formatHttpError(candidate, resp.code, raw)
                            if (resp.code == 401 || resp.code == 403) error(lastErr)
                            // Continue ladder on 410 EOL / 404 / 503
                        }
                    }
                    if (chunkOk) break
                }
                if (!chunkOk) error(lastErr.ifBlank { "NVIDIA AI scan failed" })
            }
            onProgress(1f, "AI scan complete ($activeModel)")
            allCuts
        }
    }

    internal fun formatHttpError(label: String, code: Int, body: String): String {
        val snippet = body.replace('\n', ' ').trim().take(160)
        return when (code) {
            410 -> "$label retired / End of Life (HTTP 410). Tap 'Refresh models' to pick a live free model."
            404 -> "$label not found (HTTP 404). Model or endpoint ID may have rotated."
            401, 403 -> "$label rejected API key (HTTP $code). Generate a free nvapi- key at build.nvidia.com/settings."
            429 -> "$label rate-limited (HTTP 429, ~40 RPM free tier). Wait a few seconds and retry."
            503 -> "$label temporarily overloaded (HTTP 503). Retrying another model or wait a moment."
            504 -> "$label timed out in queue (HTTP 504). Try nemotron-3.5-lightning-30b-a3b."
            else -> "$label HTTP $code: $snippet"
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
