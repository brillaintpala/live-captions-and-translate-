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
    val activeVideoKey: String = "",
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
 * App-wide singleton coordinating real-time & batch AI voice dubbing synced to video playback.
 * Key v1.6.0 fixes:
 * - Lives in `VoxLiveApp` (NEVER destroyed when leaving/rotating/minimizing the video screen!)
 * - Stores WAV clips persistently per video in `filesDir/ai_dub_cache/<videoKey>/` so closing
 *   and reopening the app **preserves 100% of pre-dubbed audio without refreshing!**
 * - Supports 1-tap `previewVoice()` testing for both offline Sherpa-ONNX packs & NVIDIA MagpieTTS.
 */
class AiDubController(
    context: Context,
    private val voicePackManager: VoicePackManager,
    private val sherpaEngine: SherpaTtsEngine,
    private val osTts: TtsSpeaker
) {
    private val rootCacheDir = File(context.filesDir, "ai_dub_cache").apply { mkdirs() }
    private val previewFile = File(context.cacheDir, "ai_voice_preview.wav")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // videoKey -> (clipKey -> WAV File)
    private val perVideoClips = ConcurrentHashMap<String, ConcurrentHashMap<String, File>>()
    private val inflight = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var activeVideoKey: String = "default"
    private var player: MediaPlayer? = null
    private var previewPlayer: MediaPlayer? = null
    private var batchJob: Job? = null
    private var batchVideoKey: String? = null
    private var lastSpokenKey: String? = null

    private val _state = MutableStateFlow(DubUiState())
    val state: StateFlow<DubUiState> = _state.asStateFlow()

    /**
     * Binds controller to a video key and IMMEDIATELY restores all previously pre-dubbed WAV clips
     * saved on disk — so closing and reopening the app restores pre-dub progress instantaneously.
     */
    fun bindVideo(videoKey: String) {
        val safe = videoKey.ifBlank { "default" }
        activeVideoKey = safe
        lastSpokenKey = null
        val map = getOrLoadMap(safe)
        val count = map.size
        val runningHere = batchJob?.isActive == true && batchVideoKey == safe
        _state.update {
            it.copy(
                activeVideoKey = safe,
                cachedClips = count,
                statusLabel = when {
                    runningHere -> it.statusLabel
                    count > 0 -> "Saved ($count clips ready)"
                    else -> "Idle"
                },
                batchProgress = if (runningHere) it.batchProgress else if (count > 0) 1f else 0f
            )
        }
    }

    fun cachedCountForVideo(videoKey: String): Int {
        val dir = File(rootCacheDir, videoKey)
        if (!dir.isDirectory) return 0
        return dir.listFiles()?.count { it.extension.equals("wav", true) && it.length() > 100L } ?: 0
    }

    fun totalCacheSizeMb(): Float {
        var bytes = 0L
        rootCacheDir.walkTopDown().filter { it.isFile }.forEach { bytes += it.length() }
        return bytes / 1_048_576f
    }

    fun getCachedClip(key: String, videoKey: String = activeVideoKey): File? {
        val map = getOrLoadMap(videoKey)
        val inMem = map[key]?.takeIf { it.exists() && it.length() > 100L }
        if (inMem != null) return inMem
        val disk = File(videoDir(videoKey), "$key.wav")
        if (disk.exists() && disk.length() > 100L) {
            map[key] = disk
            return disk
        }
        return null
    }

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

        val vKey = activeVideoKey
        val map = getOrLoadMap(vKey)
        val from = startIdx.coerceAtLeast(0)
        val to = (from + 4).coerceAtMost(cues.size)
        for (i in from until to) {
            val cue = cues[i]
            val txt = textForCue(cue).trim()
            if (txt.isEmpty()) continue
            val voiceId = if (provider == "NVIDIA") settings.nvidiaTtsVoice else "${settings.ytSelectedVoicePackId}:${settings.ytSelectedSpeakerId}"
            val key = clipKey(cue.index, txt, targetLang, provider, voiceId)
            val lockKey = "$vKey/$key"
            if (map[key]?.exists() == true || !inflight.add(lockKey)) continue
            scope.launch {
                synthesizeClip(vKey, key, txt, targetLang, settings, provider)
                inflight.remove(lockKey)
            }
        }
    }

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

        val vKey = activeVideoKey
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

        val readyFile = getCachedClip(key, vKey)
        if (readyFile != null) {
            playWav(readyFile, provider, cue.endMs - cue.startMs, settings, videoSpeed, onDuckChanged)
        } else {
            _state.update { it.copy(activeProvider = provider, statusLabel = "Synthesizing ($provider)…") }
            scope.launch {
                val generated = synthesizeClip(vKey, key, txt, targetLang, settings, provider)
                if (generated != null && lastSpokenKey == key && activeVideoKey == vKey) {
                    withContext(Dispatchers.Main) {
                        playWav(generated, provider, cue.endMs - cue.startMs, settings, videoSpeed, onDuckChanged)
                    }
                }
            }
        }
    }

    /**
     * App-scoped batch pre-dubbing — keeps running even if you close the sheet or switch tabs,
     * and persists every clip immediately to `filesDir/ai_dub_cache/<videoKey>/`.
     */
    fun startBatchDub(
        videoKey: String,
        cues: List<SubtitleCue>,
        textForCue: (SubtitleCue) -> String,
        targetLang: String,
        settings: AppSettings
    ) {
        if (cues.isEmpty()) return
        val provider = resolveProvider(settings)
        if (provider == "SYSTEM") {
            _state.update { it.copy(lastError = "Add a free NVIDIA API key or download an offline neural voice pack first.") }
            return
        }
        cancelBatchDub()
        activeVideoKey = videoKey
        batchVideoKey = videoKey
        val map = getOrLoadMap(videoKey)
        val voiceId = if (provider == "NVIDIA") settings.nvidiaTtsVoice else "${settings.ytSelectedVoicePackId}:${settings.ytSelectedSpeakerId}"

        batchJob = scope.launch {
            _state.update {
                it.copy(
                    activeVideoKey = videoKey,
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
                    if (getCachedClip(key, videoKey) == null) {
                        synthesizeClip(videoKey, key, txt, targetLang, settings, provider)
                    }
                }
                val done = idx + 1
                _state.update {
                    it.copy(
                        batchDone = done,
                        batchProgress = done.toFloat() / cues.size.coerceAtLeast(1),
                        cachedClips = map.size,
                        statusLabel = "Pre-dubbed $done / ${cues.size} ($provider)"
                    )
                }
            }
            _state.update {
                it.copy(
                    isBatchRunning = false,
                    batchProgress = 1f,
                    cachedClips = map.size,
                    statusLabel = "Saved (${map.size} clips ready)"
                )
            }
        }
    }

    /**
     * One-tap voice test right inside Models / AI Dub sheets to verify offline packs or NVIDIA MagpieTTS immediately.
     */
    fun previewVoice(
        packSpec: VoicePackSpec?,
        nvidiaApiKey: String?,
        nvidiaVoice: String,
        targetLang: String,
        speakerId: Int,
        onResult: (Result<String>) -> Unit
    ) {
        scope.launch {
            val sample = "Hello! This is a quick voice preview for live lecture dubbing."
            val res = if (packSpec != null) {
                val dir = voicePackManager.getInstalledDir(packSpec.id)
                if (dir == null) {
                    Result.failure(IllegalStateException("Voice pack not installed properly"))
                } else {
                    sherpaEngine.synthesizeToWav(
                        spec = packSpec,
                        modelDir = dir,
                        text = sample,
                        langCode = targetLang,
                        speakerId = speakerId,
                        speed = 1.0f,
                        outFile = previewFile
                    ).map { "Playing ${packSpec.name} (#$speakerId)" }
                }
            } else {
                NvidiaNimClient.synthesizeMagpieTts(
                    apiKey = nvidiaApiKey.orEmpty(),
                    text = sample,
                    languageCode = targetLang,
                    voice = nvidiaVoice,
                    outWavFile = previewFile
                ).map { "Playing NVIDIA Magpie ($nvidiaVoice)" }
            }
            withContext(Dispatchers.Main) {
                res.onSuccess { msg ->
                    playPreviewWav(previewFile)
                    onResult(Result.success(msg))
                }.onFailure { err ->
                    _state.update { it.copy(lastError = err.message) }
                    onResult(Result.failure(err))
                }
            }
        }
    }

    private fun playPreviewWav(file: File) {
        runCatching { previewPlayer?.stop(); previewPlayer?.release() }
        runCatching {
            previewPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener { runCatching { release() }; previewPlayer = null }
                start()
            }
        }
    }

    fun cancelBatchDub() {
        batchJob?.cancel()
        batchJob = null
        batchVideoKey = null
        _state.update { it.copy(isBatchRunning = false) }
    }

    fun resetCueCursor() {
        lastSpokenKey = null
    }

    fun clearVideoCache(videoKey: String = activeVideoKey) {
        if (batchVideoKey == videoKey) cancelBatchDub()
        stopPlayback()
        perVideoClips.remove(videoKey)
        runCatching { videoDir(videoKey).deleteRecursively() }
        if (videoKey == activeVideoKey) {
            _state.update { DubUiState(activeVideoKey = videoKey, statusLabel = "Cache cleared") }
        }
    }

    fun stopPlayback() {
        runCatching {
            player?.stop()
            player?.release()
        }
        player = null
        _state.update { it.copy(isSpeaking = false, statusLabel = if (it.isBatchRunning) it.statusLabel else if (it.cachedClips > 0) "Saved (${it.cachedClips} clips ready)" else "Idle") }
    }

    fun release() {
        cancelBatchDub()
        stopPlayback()
        runCatching { previewPlayer?.stop(); previewPlayer?.release() }
        previewPlayer = null
        scope.cancel()
    }

    private fun videoDir(videoKey: String): File = File(rootCacheDir, videoKey).apply { mkdirs() }

    private fun getOrLoadMap(videoKey: String): ConcurrentHashMap<String, File> =
        perVideoClips.computeIfAbsent(videoKey) { k ->
            val m = ConcurrentHashMap<String, File>()
            val dir = File(rootCacheDir, k)
            if (dir.isDirectory) {
                dir.listFiles()?.forEach { f ->
                    if (f.extension.equals("wav", true) && f.length() > 100L) {
                        m[f.nameWithoutExtension] = f
                    }
                }
            }
            m
        }

    private suspend fun synthesizeClip(
        videoKey: String,
        key: String,
        text: String,
        targetLang: String,
        settings: AppSettings,
        provider: String
    ): File? {
        val out = File(videoDir(videoKey), "$key.wav")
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
                Result.failure(IllegalStateException("No valid offline voice pack installed"))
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
            val map = getOrLoadMap(videoKey)
            map[key] = file
            if (activeVideoKey == videoKey) {
                _state.update { it.copy(cachedClips = map.size, activeProvider = provider, lastError = null) }
            }
        }.onFailure { err ->
            if (activeVideoKey == videoKey) {
                _state.update { it.copy(lastError = err.message ?: "Synthesis error") }
            }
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
