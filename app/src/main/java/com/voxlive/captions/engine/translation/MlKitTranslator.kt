package com.voxlive.captions.engine.translation

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.voxlive.captions.data.model.LanguageCatalog
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

class MlKitTranslator {

    private val modelManager = RemoteModelManager.getInstance()
    private val languageIdentifier = LanguageIdentification.getClient(
        LanguageIdentificationOptions.Builder()
            .setConfidenceThreshold(0.45f)
            .build()
    )

    // Cache open translators by "src->tgt" for ~20ms repeated calls
    private val translators = ConcurrentHashMap<String, Translator>()
    private val downloadMutex = Mutex()
    private val downloadedCache = ConcurrentHashMap.newKeySet<String>()

    suspend fun getDownloadedModels(): Set<String> = suspendCancellableCoroutine { cont ->
        modelManager.getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { models ->
                val codes = models.map { it.language.lowercase() }.toSet()
                downloadedCache.clear()
                downloadedCache.addAll(codes)
                if (cont.isActive) cont.resume(codes)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(downloadedCache.toSet())
            }
    }

    suspend fun downloadModel(langCode: String, requireWifi: Boolean = false): Result<Unit> {
        val base = LanguageCatalog.baseLangCode(langCode)
        val mlCode = TranslateLanguage.fromLanguageTag(base)
            ?: return Result.failure(IllegalArgumentException("Language '$langCode' is not available offline in ML Kit"))
        val model = TranslateRemoteModel.Builder(mlCode).build()
        val conditions = DownloadConditions.Builder().apply {
            if (requireWifi) requireWifi()
        }.build()

        return suspendCancellableCoroutine { cont ->
            modelManager.download(model, conditions)
                .addOnSuccessListener {
                    downloadedCache.add(mlCode.lowercase())
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resume(Result.failure(err))
                }
        }
    }

    suspend fun deleteModel(langCode: String): Result<Unit> {
        val base = LanguageCatalog.baseLangCode(langCode)
        val mlCode = TranslateLanguage.fromLanguageTag(base)
            ?: return Result.success(Unit)
        val model = TranslateRemoteModel.Builder(mlCode).build()

        // Close any cached translator referencing this language
        val staleKeys = translators.keys.filter { it.startsWith("$mlCode->") || it.endsWith("->$mlCode") }
        staleKeys.forEach { key -> translators.remove(key)?.close() }

        return suspendCancellableCoroutine { cont ->
            modelManager.deleteDownloadedModel(model)
                .addOnSuccessListener {
                    downloadedCache.remove(mlCode.lowercase())
                    if (cont.isActive) cont.resume(Result.success(Unit))
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resume(Result.failure(err))
                }
        }
    }

    suspend fun identifyLanguage(text: String): String? {
        val clean = text.trim()
        if (clean.length < 4) return null
        return suspendCancellableCoroutine { cont ->
            languageIdentifier.identifyLanguage(clean)
                .addOnSuccessListener { lang ->
                    if (cont.isActive) {
                        cont.resume(if (lang == "und" || lang.isBlank()) null else lang.lowercase())
                    }
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        }
    }

    fun isPairSupported(sourceLang: String, targetLang: String): Boolean {
        val src = TranslateLanguage.fromLanguageTag(LanguageCatalog.baseLangCode(sourceLang))
        val tgt = TranslateLanguage.fromLanguageTag(LanguageCatalog.baseLangCode(targetLang))
        return src != null && tgt != null
    }

    suspend fun translate(
        text: String,
        sourceLang: String,
        targetLang: String,
        allowAutoDownload: Boolean = true
    ): TranslationResult {
        val clean = text.trim()
        if (clean.isEmpty()) return TranslationResult("")

        val startMs = System.currentTimeMillis()
        val srcTag = LanguageCatalog.baseLangCode(sourceLang)
        val tgtTag = LanguageCatalog.baseLangCode(targetLang)
        if (srcTag == tgtTag) {
            return TranslationResult(clean, srcTag, "Same", 0L)
        }

        val srcMl = TranslateLanguage.fromLanguageTag(srcTag)
            ?: return TranslationResult("", error = "Unsupported offline source: $srcTag")
        val tgtMl = TranslateLanguage.fromLanguageTag(tgtTag)
            ?: return TranslationResult("", error = "Unsupported offline target: $tgtTag")

        val key = "$srcMl->$tgtMl"
        val translator = translators.getOrPut(key) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(srcMl)
                .setTargetLanguage(tgtMl)
                .build()
            Translation.getClient(options)
        }

        val needsDownload = !downloadedCache.contains(srcMl.lowercase()) ||
            !downloadedCache.contains(tgtMl.lowercase())
        if (needsDownload && allowAutoDownload) {
            downloadMutex.withLock {
                val conditions = DownloadConditions.Builder().build()
                val ready = suspendCancellableCoroutine<Boolean> { cont ->
                    translator.downloadModelIfNeeded(conditions)
                        .addOnSuccessListener {
                            downloadedCache.add(srcMl.lowercase())
                            downloadedCache.add(tgtMl.lowercase())
                            if (cont.isActive) cont.resume(true)
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(false)
                        }
                }
                if (!ready) {
                    return TranslationResult(
                        "",
                        error = "Offline pack missing ($srcMl/$tgtMl). Download in Offline tab."
                    )
                }
            }
        } else if (needsDownload && !allowAutoDownload) {
            return TranslationResult(
                "",
                error = "Offline pack not downloaded yet"
            )
        }

        return suspendCancellableCoroutine { cont ->
            translator.translate(clean)
                .addOnSuccessListener { translated ->
                    if (cont.isActive) {
                        cont.resume(
                            TranslationResult(
                                text = translated,
                                detectedLang = srcTag,
                                engine = "ML Kit",
                                latencyMs = System.currentTimeMillis() - startMs
                            )
                        )
                    }
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) {
                        cont.resume(
                            TranslationResult(
                                "",
                                error = err.message ?: "ML Kit translation failed",
                                latencyMs = System.currentTimeMillis() - startMs
                            )
                        )
                    }
                }
        }
    }

    fun close() {
        translators.values.forEach { runCatching { it.close() } }
        translators.clear()
        runCatching { languageIdentifier.close() }
    }
}
