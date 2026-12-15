package com.voxlive.captions.engine.translation

import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.data.model.TranslationMode

/**
 * Thread-safe bounded LRU cache for instant 0ms repeat phrase translation.
 */
class TranslationLruCache(private val maxEntries: Int = 1024) {
    private val map = object : LinkedHashMap<String, TranslationResult>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TranslationResult>?): Boolean {
            return size > maxEntries
        }
    }

    @Synchronized
    fun get(key: String): TranslationResult? = map[key]

    @Synchronized
    fun put(key: String, value: TranslationResult) {
        if (value.text.isNotBlank() && value.error == null) {
            map[key] = value
        }
    }

    @Synchronized
    fun clear() = map.clear()

    @Synchronized
    fun size(): Int = map.size
}

class TranslationCoordinator(
    private val mlKit: MlKitTranslator,
    private val online: OnlineTranslator = OnlineTranslator()
) {
    private val cache = TranslationLruCache(1024)
    @Volatile
    private var lastOnlinePartialAtMs: Long = 0L
    @Volatile
    private var lastOnlinePartialLen: Int = 0

    private fun shouldTranslateOnlinePartial(text: String): Boolean {
        val now = System.currentTimeMillis()
        val enoughTime = now - lastOnlinePartialAtMs >= 850L
        val enoughChange = text.length >= 8 && kotlin.math.abs(text.length - lastOnlinePartialLen) >= 6
        if (enoughTime && enoughChange) {
            lastOnlinePartialAtMs = now
            lastOnlinePartialLen = text.length
            return true
        }
        return false
    }

    suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        settings: AppSettings,
        isPartial: Boolean = false
    ): TranslationResult {
        val clean = text.trim()
        if (clean.isEmpty()) return TranslationResult("")
        if (settings.translationMode == TranslationMode.OFF) {
            return TranslationResult("", engine = "Off")
        }

        // Resolve source language with bundled ML Kit Language ID when set to "auto"
        var resolvedSource = LanguageCatalog.baseLangCode(sourceLang)
        val resolvedTarget = LanguageCatalog.baseLangCode(targetLang)
        if (resolvedSource == LanguageCatalog.AUTO_DETECT_CODE) {
            val detected = mlKit.identifyLanguage(clean)
            if (!detected.isNullOrBlank()) {
                resolvedSource = LanguageCatalog.baseLangCode(detected)
            }
        }

        if (resolvedSource != LanguageCatalog.AUTO_DETECT_CODE && resolvedSource == resolvedTarget) {
            return TranslationResult(
                text = clean,
                detectedLang = resolvedSource,
                engine = "Same",
                latencyMs = 0L
            )
        }

        val cacheKey = "$resolvedSource|$resolvedTarget|${clean.lowercase()}"
        cache.get(cacheKey)?.let { hit ->
            return hit.copy(
                detectedLang = resolvedSource.takeIf { it != LanguageCatalog.AUTO_DETECT_CODE }.orEmpty(),
                engine = "${hit.engine}·Cache",
                latencyMs = 0L
            )
        }

        val result = when (settings.translationMode) {
            TranslationMode.OFF -> TranslationResult("")
            TranslationMode.OFFLINE_ONLY -> {
                if (resolvedSource == LanguageCatalog.AUTO_DETECT_CODE) {
                    TranslationResult("", error = "Speak more words to auto-detect offline")
                } else {
                    mlKit.translate(
                        text = clean,
                        sourceLang = resolvedSource,
                        targetLang = resolvedTarget,
                        allowAutoDownload = !isPartial
                    )
                }
            }
            TranslationMode.ONLINE_FAST -> {
                // Throttled live partials keep non-ML-Kit targets (e.g. Malayalam) responsive on YouTube
                if (isPartial && !shouldTranslateOnlinePartial(clean)) {
                    TranslationResult("", engine = "Online")
                } else {
                    online.translate(
                        text = clean,
                        sourceLang = resolvedSource,
                        targetLang = resolvedTarget,
                        customLibreUrl = settings.customLibreTranslateUrl,
                        customLibreApiKey = settings.customLibreTranslateApiKey
                    )
                }
            }
            TranslationMode.AUTO_HYBRID -> {
                if (resolvedSource != LanguageCatalog.AUTO_DETECT_CODE &&
                    mlKit.isPairSupported(resolvedSource, resolvedTarget)
                ) {
                    val local = mlKit.translate(
                        text = clean,
                        sourceLang = resolvedSource,
                        targetLang = resolvedTarget,
                        allowAutoDownload = !isPartial
                    )
                    if (local.error == null && local.text.isNotBlank()) {
                        local
                    } else if (!isPartial || shouldTranslateOnlinePartial(clean)) {
                        online.translate(
                            text = clean,
                            sourceLang = resolvedSource,
                            targetLang = resolvedTarget,
                            customLibreUrl = settings.customLibreTranslateUrl,
                            customLibreApiKey = settings.customLibreTranslateApiKey
                        )
                    } else {
                        local
                    }
                } else {
                    // Unsupported in ML Kit (e.g., Malayalam, Punjabi, Nepali, Sinhala) -> throttled live online fallback
                    if (isPartial && !shouldTranslateOnlinePartial(clean)) {
                        TranslationResult("", engine = "Hybrid")
                    } else {
                        online.translate(
                            text = clean,
                            sourceLang = resolvedSource,
                            targetLang = resolvedTarget,
                            customLibreUrl = settings.customLibreTranslateUrl,
                            customLibreApiKey = settings.customLibreTranslateApiKey
                        )
                    }
                }
            }
        }

        if (result.error == null && result.text.isNotBlank()) {
            cache.put(cacheKey, result)
        }
        return result.copy(
            detectedLang = result.detectedLang.ifBlank {
                resolvedSource.takeIf { it != LanguageCatalog.AUTO_DETECT_CODE }.orEmpty()
            }
        )
    }

    fun clearCache() = cache.clear()
}
