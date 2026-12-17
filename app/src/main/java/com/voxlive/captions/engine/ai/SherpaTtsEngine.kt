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
 * Thread-safe wrapper over sherpa-onnx v2.0.4 OfflineTts.
 * Dynamically locates model files inside extracted VoicePackManager directories
 * (Supertonic-3, Kokoro, Kitten, Piper VITS) and synthesizes natural 22/24 kHz WAV files on-device.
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
                    return@withLock Result.success(tts!!.numSpeakers())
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
                val engine = tts ?: error("TTS engine failed to initialize")
                val safeSid = speakerId.coerceIn(0, (engine.numSpeakers() - 1).coerceAtLeast(0))
                val safeSpeed = speed.coerceIn(0.6f, 1.8f)

                val audio = if (spec.kind == VoicePackKind.SUPERTONIC) {
                    val base = LanguageCatalog.baseLangCode(langCode).ifBlank { "en" }
                    val genCfg = GenerationConfig(
                        sid = safeSid,
                        speed = safeSpeed,
                        numSteps = 6,
                        extra = mapOf("lang" to base)
                    )
                    engine.generateWithConfig(text = clean, config = genCfg)
                } else {
                    engine.generate(text = clean, sid = safeSid, speed = safeSpeed)
                }

                if (audio.samples.isEmpty()) error("Model generated empty audio")
                outFile.parentFile?.mkdirs()
                val ok = audio.save(outFile.absolutePath)
                if (!ok || !outFile.exists() || outFile.length() == 0L) {
                    error("Failed writing synthesized WAV")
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
        val files = dir.listFiles().orEmpty()
        fun findFile(predicate: (File) -> Boolean): String =
            files.firstOrNull(predicate)?.absolutePath.orEmpty()

        val espeakDir = File(dir, "espeak-ng-data").takeIf { it.isDirectory }?.absolutePath.orEmpty()
        val lexicons = files
            .filter { it.name.startsWith("lexicon") && it.name.endsWith(".txt") }
            .sortedBy { it.name }
            .joinToString(",") { it.absolutePath }

        val modelCfg = when (spec.kind) {
            VoicePackKind.SUPERTONIC -> OfflineTtsModelConfig(
                supertonic = OfflineTtsSupertonicModelConfig(
                    durationPredictor = findFile { it.name.contains("duration_predictor") && it.name.endsWith(".onnx") },
                    textEncoder = findFile { it.name.contains("text_encoder") && it.name.endsWith(".onnx") },
                    vectorEstimator = findFile { it.name.contains("vector_estimator") && it.name.endsWith(".onnx") },
                    vocoder = findFile { it.name.contains("vocoder") && it.name.endsWith(".onnx") },
                    ttsJson = findFile { it.name == "tts.json" },
                    unicodeIndexer = findFile { it.name == "unicode_indexer.bin" },
                    voiceStyle = findFile { it.name == "voice.bin" }
                ),
                numThreads = 4,
                debug = false,
                provider = "cpu"
            )
            VoicePackKind.KOKORO -> OfflineTtsModelConfig(
                kokoro = OfflineTtsKokoroModelConfig(
                    model = findFile { it.name.endsWith(".onnx") },
                    voices = findFile { it.name == "voices.bin" },
                    tokens = findFile { it.name == "tokens.txt" },
                    dataDir = espeakDir,
                    lexicon = lexicons
                ),
                numThreads = 4,
                debug = false,
                provider = "cpu"
            )
            VoicePackKind.KITTEN -> OfflineTtsModelConfig(
                kitten = OfflineTtsKittenModelConfig(
                    model = findFile { it.name.endsWith(".onnx") },
                    voices = findFile { it.name == "voices.bin" },
                    tokens = findFile { it.name == "tokens.txt" },
                    lexicon = lexicons
                ),
                numThreads = 4,
                debug = false,
                provider = "cpu"
            )
            VoicePackKind.PIPER -> OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = findFile { it.name.endsWith(".onnx") },
                    tokens = findFile { it.name == "tokens.txt" },
                    dataDir = espeakDir,
                    lexicon = lexicons
                ),
                numThreads = 4,
                debug = false,
                provider = "cpu"
            )
        }
        return OfflineTtsConfig(model = modelCfg, maxNumSentences = 2)
    }
}
