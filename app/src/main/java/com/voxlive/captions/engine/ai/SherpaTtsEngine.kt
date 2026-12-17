package com.voxlive.captions.engine.ai

import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKittenModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.voxlive.captions.data.model.LanguageCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Thread-safe wrapper over sherpa-onnx **v1.13.8** OfflineTts (16 KB page aligned, ONNX Runtime 1.28.2).
 * Unlike v2.0.x (which dropped/ignored espeak-ng `dataDir`), v1.13.8 supports:
 * - Full `espeak-ng-data` phonemization for Piper VITS, Kokoro, and Kitten models
 * - Native Supertonic-3 multilingual synthesis (31 languages, zero espeak dependency)
 */
class SherpaTtsEngine {

    private val mutex = Mutex()
    private var loadedPackId: String? = null
    private var loadedKind: VoicePackKind? = null
    private var tts: OfflineTts? = null

    suspend fun ensureLoaded(spec: VoicePackSpec, modelDir: File): Result<Int> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (loadedPackId == spec.id && tts != null) {
                    return@withLock Result.success(tts!!.numSpeakers().coerceAtLeast(1))
                }
                releaseInternal()
                runCatching {
                    val config = buildConfig(spec, modelDir)
                    val instance = OfflineTts(assetManager = null, config = config)
                    tts = instance
                    loadedPackId = spec.id
                    loadedKind = spec.kind
                    instance.numSpeakers().coerceAtLeast(1)
                }
            }
        }

    suspend fun synthesizeToWav(
        spec: VoicePackSpec,
        modelDir: File,
        text: String,
        langCode: String,
        speakerId: Int,
        speed: Float,
        outFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Empty text"))

        mutex.withLock {
            runCatching {
                if (loadedPackId != spec.id || tts == null) {
                    releaseInternal()
                    val config = buildConfig(spec, modelDir)
                    tts = OfflineTts(assetManager = null, config = config)
                    loadedPackId = spec.id
                    loadedKind = spec.kind
                }
                val engine = tts ?: error("Offline TTS engine failed to initialize")
                val safeSid = speakerId.coerceIn(0, (engine.numSpeakers() - 1).coerceAtLeast(0))
                val safeSpeed = speed.coerceIn(0.6f, 1.8f)

                val audio = if (spec.kind == VoicePackKind.SUPERTONIC) {
                    val base = LanguageCatalog.baseLangCode(langCode).ifBlank { "en" }
                    val genCfg = GenerationConfig(
                        sid = safeSid,
                        speed = safeSpeed,
                        numSteps = 5,
                        extra = mapOf("lang" to base)
                    )
                    engine.generateWithConfig(text = clean, config = genCfg)
                } else {
                    engine.generate(text = clean, sid = safeSid, speed = safeSpeed)
                }

                if (audio.samples.isEmpty()) error("${spec.name} generated empty audio")
                outFile.parentFile?.mkdirs()
                val ok = audio.save(outFile.absolutePath)
                if (!ok || !outFile.exists() || outFile.length() == 0L) {
                    error("Failed writing synthesized WAV file")
                }
                outFile
            }
        }
    }

    fun release() {
        releaseInternal()
    }

    private fun releaseInternal() {
        runCatching { tts?.release() }
        tts = null
        loadedPackId = null
        loadedKind = null
    }

    private fun buildConfig(spec: VoicePackSpec, dir: File): OfflineTtsConfig {
        val allFiles = dir.walkTopDown().maxDepth(3).filter { it.isFile }.toList()
        fun findFile(predicate: (File) -> Boolean): String =
            allFiles.firstOrNull(predicate)?.absolutePath.orEmpty()

        val espeakDir = dir.walkTopDown().maxDepth(3)
            .firstOrNull { it.isDirectory && it.name == "espeak-ng-data" }
            ?.absolutePath.orEmpty()

        val lexicons = allFiles
            .filter { it.name.startsWith("lexicon") && it.name.endsWith(".txt") }
            .sortedBy { it.name }
            .joinToString(",") { it.absolutePath }

        val modelCfg = when (spec.kind) {
            VoicePackKind.SUPERTONIC -> {
                val dp = findFile { it.name.contains("duration_predictor") && it.name.endsWith(".onnx") }
                val te = findFile { it.name.contains("text_encoder") && it.name.endsWith(".onnx") }
                val ve = findFile { it.name.contains("vector_estimator") && it.name.endsWith(".onnx") }
                val vo = findFile { it.name.contains("vocoder") && it.name.endsWith(".onnx") }
                val tj = findFile { it.name == "tts.json" }
                val ui = findFile { it.name == "unicode_indexer.bin" }
                val vs = findFile { it.name == "voice.bin" }
                val missing = buildList {
                    if (dp.isEmpty()) add("duration_predictor.onnx")
                    if (te.isEmpty()) add("text_encoder.onnx")
                    if (ve.isEmpty()) add("vector_estimator.onnx")
                    if (vo.isEmpty()) add("vocoder.onnx")
                    if (tj.isEmpty()) add("tts.json")
                    if (ui.isEmpty()) add("unicode_indexer.bin")
                    if (vs.isEmpty()) add("voice.bin")
                }
                if (missing.isNotEmpty()) error("Pack incomplete (missing ${missing.joinToString()}) — delete & re-download")
                OfflineTtsModelConfig(
                    supertonic = OfflineTtsSupertonicModelConfig(
                        durationPredictor = dp,
                        textEncoder = te,
                        vectorEstimator = ve,
                        vocoder = vo,
                        ttsJson = tj,
                        unicodeIndexer = ui,
                        voiceStyle = vs
                    ),
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                )
            }
            VoicePackKind.KOKORO -> {
                val model = findFile { it.name.endsWith(".onnx") }
                val voices = findFile { it.name == "voices.bin" }
                val tokens = findFile { it.name == "tokens.txt" }
                if (model.isEmpty() || voices.isEmpty() || tokens.isEmpty()) {
                    error("Kokoro pack incomplete — delete & re-download")
                }
                if (espeakDir.isEmpty() && lexicons.isEmpty()) {
                    error("Kokoro pack missing espeak-ng-data — delete & re-download")
                }
                OfflineTtsModelConfig(
                    kokoro = OfflineTtsKokoroModelConfig(
                        model = model,
                        voices = voices,
                        tokens = tokens,
                        dataDir = espeakDir,
                        lexicon = lexicons
                    ),
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                )
            }
            VoicePackKind.KITTEN -> {
                val model = findFile { it.name.endsWith(".onnx") }
                val voices = findFile { it.name == "voices.bin" }
                val tokens = findFile { it.name == "tokens.txt" }
                if (model.isEmpty() || voices.isEmpty() || tokens.isEmpty()) {
                    error("Kitten pack incomplete — delete & re-download")
                }
                if (espeakDir.isEmpty()) {
                    error("Kitten pack missing espeak-ng-data — delete & re-download")
                }
                // Note: sherpa-onnx v1.13.8 OfflineTtsKittenModelConfig uses dataDir (no lexicon field)
                OfflineTtsModelConfig(
                    kitten = OfflineTtsKittenModelConfig(
                        model = model,
                        voices = voices,
                        tokens = tokens,
                        dataDir = espeakDir
                    ),
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                )
            }
            VoicePackKind.PIPER -> {
                val model = findFile { it.name.endsWith(".onnx") }
                val tokens = findFile { it.name == "tokens.txt" }
                if (model.isEmpty() || tokens.isEmpty()) {
                    error("Piper pack incomplete — delete & re-download")
                }
                if (espeakDir.isEmpty() && lexicons.isEmpty()) {
                    error("Piper pack missing espeak-ng-data — delete & re-download")
                }
                OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = model,
                        tokens = tokens,
                        dataDir = espeakDir,
                        lexicon = lexicons
                    ),
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                )
            }
        }
        return OfflineTtsConfig(model = modelCfg, maxNumSentences = 1)
    }
}
