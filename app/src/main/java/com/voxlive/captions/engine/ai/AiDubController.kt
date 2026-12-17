package com.voxlive.captions.engine.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.engine.tts.TtsSpeaker
import com.voxlive.captions.engine.youtube.SubtitleCue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class DubUiState(
    val statusLabel: String = "Idle",
    val activeProvider: String = "",
    val isSpeaking: Boolean = false,
    val isBatchRunning: Boolean = false,
    val batchProgress: Float = 0f,
    val batchDone: Int = 0,
    val batchTotal: Int = 0,
    val cachedClips: Int = 0,
    val lastError: String? = null
)

/**
 * Coordinates real-time & batch AI voice dubbing synced to video playback.
 * Priority when provider == "AUTO":
 *   1) NVIDIA MagpieTTS Multilingual v2607 (if free `nvapi-...` key is set)
 *   2) Downloaded Sherpa-ONNX offline neural voice pack (Supertonic-3 / Kokoro / Kitten / Piper)
 *   3) Android OS TTS fallback
 */
class AiDubController(
    context: Context,
    private val voicePackManager: VoicePackManager,
    private val sherpaEngine: SherpaTtsEngine,
    private val osTts: TtsSpeaker
) {
    private val cacheDir = File(context.cacheDir, "ai_dub_clips").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clipFiles = ConcurrentHashMap<String, File>()
    private val inflight = ConcurrentHashMap.newKeySet<String>()

    private var player: MediaPlayer? = null
    private var batchJob: Job? = null
    private var lastSpokenKey: String? = null

    private val _state = MutableStateFlow(DubUiState())
    val state: StateFlow<DubUiState> = _state.asStateFlow()

    fun getCachedClip(key: String): File? = clipFiles[key]?.takeIf { it.exists() && it.length() > 100L }

    fun getAllCachedClips(): Map<String, File> = clipFiles.filterValues { it.exists() && it.length() > 100L }

    fun resolveProvider(settings: AppSettings): String = when (settings.ytDubProvider) {
        "NVIDIA" -> if (settings.nvidiaApiKey.isNotBlank()) "NVIDIA" else fallbackLocal(settings)
        "SHERPA" -> if (hasVoicePack(settings)) "SHERPA" else "SYSTEM"
        "SYSTEM" -> "SYSTEM"
        else -> when {
            settings.nvidiaApiKey.isNotBlank() -> "NVIDIA"
            hasVoicePack(settings) -> "SHERPA"
            else -> "SYSTEM"
        }
    }

    private fun fallbackLocal(settings: AppSettings): String =
        if (hasVoicePack(settings)) "SHERPA" else "SYSTEM"

    private fun hasVoicePack(settings: AppSettings): Boolean =
        voicePackManager.getInstalledDir(settings.ytSelectedVoicePackId) != null ||
            voicePackManager.getFirstInstalled() != null

    fun clipKey(cueIndex: Int, text: String, lang: String, provider: String, voiceId: String): String {
        val hash = (text + "|" + lang + "|" + provider + "|" + voiceId).hashCode().toUInt().toString(16)
        return "${cueIndex}_$hash"
    }

    /**
     * Ensures audio is synthesized ahead of time for the active cue + next 3 cues so playback feels instant.
     */
    fun prefetchLookAhead(
        cues: List<SubtitleCue>,
        startIdx: Int,
        textForCue: (SubtitleCue) -> String,
        targetLang: String,
        settings: AppSettings
    ) {
        if (!settings.ytDubEnabled || cues.isEmpty()) return
        val provider = resolveProvider(settings)
        if (provider == "SYSTEM") return

        val from = startIdx.coerceAtLeast(0)
        val to = (from + 4).coerceAtMost(cues.size)
        for (i in from until to) {
            val cue = cues[i]
            val txt = textForCue(cue).trim()
            if (txt.isEmpty()) continue
            val voiceId = if (provider == "NVIDIA") settings.nvidiaTtsVoice else "${settings.ytSelectedVoicePackId}:${settings.ytSelectedSpeakerId}"
            val key = clipKey(cue.index, txt, targetLang, provider, voiceId)
            if (clipFiles[key]?.exists() == true || !inflight.add(key)) continue
            scope.launch {
                synthesizeClip(key, txt, targetLang, settings, provider)
                inflight.remove(key)
            }
        }
    }

    /**
     * Plays the dub clip for `cue` if not already spoken; returns true while AI audio is actively speaking
     * so the player can duck original video audio smoothly.
     */
    fun onCueTick(
        cue: SubtitleCue?,
        spokenText: String,
        targetLang: String,
        settings: AppSettings,
        isVideoPlaying: Boolean,
        videoSpeed: Float,
        onDuckChanged: (Boolean) -> Unit
    ) {
        if (!settings.ytDubEnabled || !isVideoPlaying || cue == null) {
            if (_state.value.isSpeaking) {
                stopPlayback()
                onDuckChanged(false)
            }
            return
        }
        val txt = spokenText.trim()
        if (txt.isEmpty()) return

        val provider = resolveProvider(settings)
        val voiceId = if (provider == "NVIDIA") settings.nvidiaTtsVoice else "${settings.ytSelectedVoicePackId}:${settings.ytSelectedSpeakerId}"
        val key = clipKey(cue.index, txt, targetLang, provider, voiceId)
        if (key == lastSpokenKey) return
        lastSpokenKey = key

        if (provider == "SYSTEM") {
            _state.update { it.copy(activeProvider = "OS TTS", statusLabel = "Speaking (OS TTS)", isSpeaking = true) }
            onDuckChanged(true)
            osTts.speak(txt, targetLang, speechRate = videoSpeed.coerceIn(0.8f, 1.5f), pitch = 1.0f)
            return
        }

        val readyFile = clipFiles[key]?.takeIf { it.exists() && it.length() > 100L }
        if (readyFile != null) {
            playWav(readyFile, provider, cue.endMs - cue.startMs, settings, videoSpeed, onDuckChanged)
        } else {
            _state.update { it.copy(activeProvider = provider, statusLabel = "Synthesizing ($provider)…") }
            scope.launch {
                val generated = synthesizeClip(key, txt, targetLang, settings, provider)
                if (generated != null && lastSpokenKey == key) {
                    withContext(Dispatchers.Main) {
                        playWav(generated, provider, cue.endMs - cue.startMs, settings, videoSpeed, onDuckChanged)
                    }
                }
            }
        }
    }

    /**
     * Batch pre-generates AI dub clips for the entire video transcript with a real progress bar!
     */
    fun startBatchDub(
        cues: List<SubtitleCue>,
        textForCue: (SubtitleCue) -> String,
        targetLang: String,
        settings: AppSettings
    ) {
        cancelBatchDub()
        if (cues.isEmpty()) return
        val provider = resolveProvider(settings)
        if (provider == "SYSTEM") {
            _state.update { it.copy(lastError = "Add a free NVIDIA API key or download an offline neural voice pack first.") }
            return
        }
        val voiceId = if (provider == "NVIDIA") settings.nvidiaTtsVoice else "${settings.ytSelectedVoicePackId}:${settings.ytSelectedSpeakerId}"
        batchJob = scope.launch {
            _state.update {
                it.copy(
                    isBatchRunning = true,
                    batchProgress = 0f,
                    batchDone = 0,
                    batchTotal = cues.size,
                    activeProvider = provider,
                    statusLabel = "Pre-dubbing with $provider…",
                    lastError = null
                )
            }
            cues.forEachIndexed { idx, cue ->
                val txt = textForCue(cue).trim()
                if (txt.isNotEmpty()) {
                    val key = clipKey(cue.index, txt, targetLang, provider, voiceId)
                    if (clipFiles[key]?.exists() != true) {
                        synthesizeClip(key, txt, targetLang, settings, provider)
                    }
                }
                val done = idx + 1
                _state.update {
                    it.copy(
                        batchDone = done,
                        batchProgress = done.toFloat() / cues.size.coerceAtLeast(1),
                        cachedClips = clipFiles.size,
                        statusLabel = "Dubbed $done / ${cues.size} ($provider)"
                    )
                }
            }
            _state.update {
                it.copy(
                    isBatchRunning = false,
                    batchProgress = 1f,
                    cachedClips = clipFiles.size,
                    statusLabel = "Ready (${clipFiles.size} clips cached)"
                )
            }
        }
    }

    fun cancelBatchDub() {
        batchJob?.cancel()
        batchJob = null
        _state.update { it.copy(isBatchRunning = false, statusLabel = "Idle") }
    }

    fun resetCueCursor() {
        lastSpokenKey = null
    }

    fun clearCache() {
        cancelBatchDub()
        stopPlayback()
        clipFiles.clear()
        runCatching { cacheDir.listFiles()?.forEach { it.delete() } }
        _state.update { DubUiState() }
    }

    fun stopPlayback() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        _state.update { it.copy(isSpeaking = false, statusLabel = if (it.isBatchRunning) it.statusLabel else "Idle") }
    }

    fun release() {
        cancelBatchDub()
        stopPlayback()
        scope.cancel()
    }

    private suspend fun synthesizeClip(
        key: String,
        text: String,
        targetLang: String,
        settings: AppSettings,
        provider: String
    ): File? {
        val out = File(cacheDir, "$key.wav")
        val res = if (provider == "NVIDIA") {
            NvidiaNimClient.synthesizeMagpieTts(
                apiKey = settings.nvidiaApiKey,
                text = text,
                languageCode = targetLang,
                voice = settings.nvidiaTtsVoice,
                outWavFile = out
            )
        } else {
            val packDir = voicePackManager.getInstalledDir(settings.ytSelectedVoicePackId)
            val spec = if (packDir != null) VoicePackManager.findById(settings.ytSelectedVoicePackId) else null
            val resolved = if (spec != null && packDir != null) spec to packDir else voicePackManager.getFirstInstalled()
            if (resolved == null) {
                Result.failure(IllegalStateException("No offline voice pack downloaded"))
            } else {
                sherpaEngine.synthesizeToWav(
                    spec = resolved.first,
                    modelDir = resolved.second,
                    text = text,
                    langCode = targetLang,
                    speakerId = settings.ytSelectedSpeakerId,
                    speed = 1.0f,
                    outFile = out
                )
            }
        }
        return res.onSuccess { file ->
            clipFiles[key] = file
            _state.update { it.copy(cachedClips = clipFiles.size, activeProvider = provider, lastError = null) }
        }.onFailure { err ->
            _state.update { it.copy(lastError = err.message ?: "Synthesis error") }
        }.getOrNull()
    }

    private fun playWav(
        file: File,
        provider: String,
        cueWindowMs: Long,
        settings: AppSettings,
        videoSpeed: Float,
        onDuckChanged: (Boolean) -> Unit
    ) {
        stopPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                val durMs = duration.coerceAtLeast(1)
                var playSpeed = videoSpeed.coerceIn(0.75f, 1.6f)
                if (settings.ytDubSpeedMatch && cueWindowMs > 500L && durMs > cueWindowMs) {
                    playSpeed = (durMs.toFloat() / cueWindowMs.toFloat()).coerceIn(1.0f, 1.48f)
                }
                runCatching {
                    playbackParams = PlaybackParams().setSpeed(playSpeed).setPitch(1.0f)
                }
                setOnCompletionListener {
                    stopPlayback()
                    onDuckChanged(false)
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    onDuckChanged(false)
                    true
                }
                start()
            }
            player = mp
            _state.update { it.copy(isSpeaking = true, activeProvider = provider, statusLabel = "Speaking ($provider)") }
            onDuckChanged(true)
        }.onFailure { err ->
            onDuckChanged(false)
            _state.update { it.copy(lastError = "Audio play failed: ${err.message}") }
        }
    }
}
