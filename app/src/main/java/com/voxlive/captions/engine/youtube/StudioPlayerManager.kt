package com.voxlive.captions.engine.youtube

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.storage.ActiveAppState
import com.voxlive.captions.data.storage.RecentVideoEntry
import com.voxlive.captions.data.storage.VideoSessionStore
import com.voxlive.captions.engine.ai.AiDubController
import com.voxlive.captions.engine.ai.BlueSkipStateMachine
import com.voxlive.captions.engine.ai.CutSegment
import com.voxlive.captions.engine.ai.LectureCutterEngine
import com.voxlive.captions.engine.translation.TranslationCoordinator
import com.voxlive.captions.service.StudioPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class StudioUiSnapshot(
    val videoKey: String = "",
    val media: ExtractedMedia? = null,
    val isLocalFile: Boolean = false,
    val loadingMedia: Boolean = false,
    val errorMsg: String? = null,
    val isPlaying: Boolean = false,
    val userWantsPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val audioOnly: Boolean = false,
    val captionsOff: Boolean = false,
    val selectedTrack: ExtractedCaptionTrack? = null,
    val cues: List<SubtitleCue> = emptyList(),
    val activeCueIdx: Int = -1,
    val cutSegments: List<CutSegment> = emptyList(),
    val skippedBanner: CutSegment? = null,
    val liveVoskTranslated: String = "",
    val translatedVersion: Int = 0
)

/**
 * App-wide persistent ExoPlayer + AI Dubbing + BLUE-skip + Translation coordinator (v1.7.0).
 * Keeps audio/video/AI-dub streaming seamlessly when the user presses Home, locks screen,
 * switches apps, or rotates — paired with `StudioPlaybackService` (`mediaPlayback` foreground service)!
 */
@UnstableApi
class StudioPlayerManager(
    private val context: Context,
    private val sessionStore: VideoSessionStore,
    private val dubController: AiDubController,
    private val translationCoordinator: TranslationCoordinator,
    private val settingsProvider: () -> AppSettings,
    private val bestVoskDirProvider: (String) -> File?
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val voskBridge = ExoPlayerVoskBridge()
    val skipMachine = BlueSkipStateMachine()
    val translatedMap = ConcurrentHashMap<String, String>()

    val exoPlayer: ExoPlayer = run {
        val tee = TeeAudioProcessor(voskBridge)
        val audioSink = DefaultAudioSink.Builder(context)
            .setAudioProcessors(arrayOf(tee))
            .build()
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                ctx: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = audioSink
        }
        ExoPlayer.Builder(context, renderersFactory).build().apply {
            playWhenReady = false
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setAudioOffloadPreferences(
                    TrackSelectionParameters.AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                        .build()
                )
                .build()
        }
    }

    private val _ui = MutableStateFlow(StudioUiSnapshot())
    val ui: StateFlow<StudioUiSnapshot> = _ui.asStateFlow()

    private var retried403 = false
    private var pausedByDubHold = false
    private var bannerClearJob: Job? = null
    private var lastTranslateKey = ""

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                _ui.update { it.copy(isPlaying = playing) }
                if (playing) ensureForegroundService()
            }
            override fun onPlaybackStateChanged(state: Int) {
                _ui.update {
                    it.copy(
                        isBuffering = state == Player.STATE_BUFFERING,
                        durationMs = if (state == Player.STATE_READY) exoPlayer.duration.coerceAtLeast(0L) else it.durationMs
                    )
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                val st = _ui.value
                if (!retried403 && !st.isLocalFile && st.media != null) {
                    retried403 = true
                    openVideo(st.media.sourceUrl, isRetry = true)
                } else {
                    _ui.update { it.copy(errorMsg = "Playback error: ${error.localizedMessage ?: "Try audio only or re-open link."}") }
                }
            }
        })

        // App-wide 100ms sync loop (keeps running smoothly in background / screen off!)
        scope.launch {
            var tick = 0
            while (true) {
                val st = _ui.value
                val s = settingsProvider()
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.coerceAtLeast(0L)

                if (st.media != null) {
                    // Sync speed / repeat smoothly
                    val targetSpeed = s.ytPlaybackSpeed.coerceIn(0.25f, 3.0f)
                    if (kotlin.math.abs(exoPlayer.playbackParameters.speed - targetSpeed) > 0.01f) {
                        exoPlayer.playbackParameters = PlaybackParameters(targetSpeed)
                    }
                    val targetRepeat = if (s.ytRepeatVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                    if (exoPlayer.repeatMode != targetRepeat) exoPlayer.repeatMode = targetRepeat

                    // Exact BLUE segment rule
                    val skipTarget = skipMachine.checkSkip(pos, st.cutSegments, s.ytCutEnabled)
                    if (skipTarget != null && exoPlayer.isPlaying) {
                        exoPlayer.seekTo(skipTarget.endMs)
                        dubController.resetCueCursor()
                        showSkippedBanner(skipTarget)
                    }

                    // Active cue + continuous ducking (prevents original audio popping back between cues!)
                    val cues = st.cues
                    val idx = if (cues.isNotEmpty()) {
                        SubtitleParser.findActiveCueIndex(cues, (pos + s.ytSubSyncOffsetMs).coerceAtLeast(0L))
                    } else -1

                    if (s.ytDubEnabled && st.userWantsPlaying) {
                        // Hold original volume steadily at user setting (default 0% muted = zero clash!)
                        val targetVol = s.ytDubOriginalVolume.coerceIn(0f, 1f)
                        if (kotlin.math.abs(exoPlayer.volume - targetVol) > 0.01f) {
                            exoPlayer.volume = targetVol
                        }
                        if (cues.isNotEmpty() && idx >= 0) {
                            val cue = cues[idx]
                            val tgt = s.targetLang
                            val textForDub: (SubtitleCue) -> String = { c ->
                                if (s.ytTranslateMode == "OFF" || s.ytTranslateMode == "YT_TLANG") c.text
                                else translatedMap["$tgt|${c.index}"].orEmpty().ifBlank { c.text }
                            }
                            dubController.prefetchLookAhead(cues, idx, textForDub, tgt, s)
                            val holdVideo = dubController.onCueTick(
                                cue = cue,
                                spokenText = textForDub(cue),
                                targetLang = tgt,
                                settings = s,
                                allowPlayback = true,
                                videoSpeed = targetSpeed
                            )
                            if (holdVideo && !pausedByDubHold && exoPlayer.isPlaying) {
                                pausedByDubHold = true
                                exoPlayer.pause()
                            } else if (!holdVideo && pausedByDubHold) {
                                pausedByDubHold = false
                                exoPlayer.play()
                            }
                        }
                    } else {
                        if (pausedByDubHold) {
                            pausedByDubHold = false
                            if (st.userWantsPlaying) exoPlayer.play()
                        }
                        if (exoPlayer.volume < 0.99f) exoPlayer.volume = 1f
                        dubController.onCueTick(null, "", s.targetLang, s, false, 1f)
                    }

                    // Look-ahead ML Kit / Hybrid translation
                    if (cues.isNotEmpty() && !st.captionsOff && s.ytTranslateMode != "OFF" && s.ytTranslateMode != "YT_TLANG") {
                        val trKey = "${st.videoKey}|$idx|${s.targetLang}|${s.ytTranslateMode}"
                        if (trKey != lastTranslateKey) {
                            lastTranslateKey = trKey
                            translateLookAhead(cues, idx, st.selectedTrack?.languageTag?.removeSuffix("-orig") ?: s.sourceLang, s.targetLang, s)
                        }
                    }

                    if (pos != st.positionMs || dur != st.durationMs || idx != st.activeCueIdx) {
                        _ui.update { it.copy(positionMs = pos, durationMs = dur, activeCueIdx = idx) }
                    }

                    tick++
                    if (tick % 30 == 0) persistSnapshot()
                }
                delay(100L)
            }
        }
    }

    private fun translateLookAhead(
        cues: List<SubtitleCue>,
        activeIdx: Int,
        srcLang: String,
        tgtLang: String,
        settings: AppSettings
    ) {
        scope.launch {
            val start = activeIdx.coerceAtLeast(0)
            val end = (start + 9).coerceAtMost(cues.size)
            var changed = false
            for (i in start until end) {
                val key = "$tgtLang|$i"
                if (translatedMap.containsKey(key)) continue
                val txt = cues[i].text
                if (txt.isBlank()) continue
                val res = translationCoordinator.translate(txt, srcLang, tgtLang, settings, isPartial = false)
                if (res.text.isNotBlank()) {
                    translatedMap[key] = res.text
                    changed = true
                }
            }
            if (changed) _ui.update { it.copy(translatedVersion = it.translatedVersion + 1) }
        }
    }

    fun openVideo(rawUrl: String, isRetry: Boolean = false, resumeOverrideMs: Long? = null) {
        val trimmed = SubtitleParser.extractUrl(rawUrl) ?: rawUrl.trim()
        if (trimmed.isEmpty()) return
        val vKey = VideoSessionStore.videoKeyFor(trimmed)

        // If this exact video is ALREADY loaded in memory (reopened app from Recents!), do NOT reload!
        if (!isRetry && _ui.value.videoKey == vKey && _ui.value.media != null) {
            ensureForegroundService()
            return
        }

        val cachedMeta = if (!isRetry) sessionStore.loadMeta(vKey) else null
        val resumeMs = resumeOverrideMs ?: cachedMeta?.lastPositionMs ?: 0L
        val s = settingsProvider()

        dubController.bindVideo(vKey)
        sessionStore.saveActiveState(ActiveAppState(lastScreen = "PLAYER", lastVideoUrl = trimmed, lastIsLocalFile = false))
        if (!isRetry) retried403 = false
        pausedByDubHold = false

        _ui.update {
            it.copy(
                videoKey = vKey,
                isLocalFile = false,
                loadingMedia = true,
                errorMsg = null,
                userWantsPlaying = true
            )
        }

        scope.launch {
            NewPipeYouTubeEngine.extract(trimmed)
                .onSuccess { extracted ->
                    sessionStore.upsertRecent(
                        RecentVideoEntry(
                            videoKey = vKey,
                            url = extracted.sourceUrl,
                            title = extracted.title.ifBlank { trimmed },
                            uploaderName = extracted.uploaderName,
                            durationSec = extracted.durationSec,
                            lastPositionMs = resumeMs,
                            isLocalFile = false
                        )
                    )
                    val cur = _ui.value
                    val playUrl = if (cur.audioOnly) extracted.audioStreamUrl ?: extracted.hlsUrl ?: extracted.videoStreamUrl
                    else extracted.bestPlayableUrl
                    if (playUrl != null) {
                        val pos = if (isRetry) exoPlayer.currentPosition else resumeMs
                        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(playUrl)))
                        exoPlayer.prepare()
                        if (pos > 1500L) exoPlayer.seekTo(pos)
                        exoPlayer.playbackParameters = PlaybackParameters(s.ytPlaybackSpeed.coerceIn(0.25f, 3.0f))
                        exoPlayer.repeatMode = if (s.ytRepeatVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                        exoPlayer.playWhenReady = true
                        ensureForegroundService()
                    } else {
                        _ui.update { it.copy(errorMsg = "No playable stream URL returned.") }
                    }

                    if (!isRetry) {
                        skipMachine.reset()
                        dubController.resetCueCursor()
                        translatedMap.clear()
                        cachedMeta?.translations?.let { translatedMap.putAll(it) }
                        val restoredCues = cachedMeta?.cues.orEmpty()
                        val restoredCuts = cachedMeta?.cuts.orEmpty()
                        val pref = NewPipeYouTubeEngine.pickPreferredTrack(extracted.captionTracks, s.sourceLang)
                        _ui.update {
                            it.copy(
                                media = extracted,
                                loadingMedia = false,
                                cues = restoredCues,
                                cutSegments = restoredCuts,
                                selectedTrack = pref,
                                captionsOff = restoredCues.isEmpty() && pref == null,
                                translatedVersion = it.translatedVersion + 1
                            )
                        }
                        if (s.ytUseSponsorBlock && restoredCuts.none { it.source == "SponsorBlock" }) {
                            val sb = LectureCutterEngine.fetchSponsorBlockSegments(extracted.sourceUrl)
                            if (sb.isNotEmpty()) {
                                _ui.update { st -> st.copy(cutSegments = LectureCutterEngine.mergeSegments(st.cutSegments + sb)) }
                                persistSnapshot()
                            }
                        }
                        if (pref != null && restoredCues.isEmpty()) {
                            val tlang = if (s.ytTranslateMode == "YT_TLANG") s.targetLang else null
                            loadTrack(pref, useTlangTarget = tlang, clearExisting = true)
                        }
                    } else {
                        _ui.update { it.copy(media = extracted, loadingMedia = false) }
                    }
                }
                .onFailure { err ->
                    _ui.update { it.copy(loadingMedia = false, errorMsg = err.message ?: "Could not load video link.") }
                }
        }
    }

    fun openLocalUri(uri: Uri) {
        val urlStr = uri.toString()
        val vKey = VideoSessionStore.videoKeyFor(urlStr)
        if (_ui.value.videoKey == vKey && _ui.value.media != null) {
            ensureForegroundService()
            return
        }
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: "Local media"
        val cachedMeta = sessionStore.loadMeta(vKey)
        dubController.bindVideo(vKey)
        sessionStore.saveActiveState(ActiveAppState(lastScreen = "PLAYER", lastVideoUrl = urlStr, lastIsLocalFile = true))

        translatedMap.clear()
        cachedMeta?.translations?.let { translatedMap.putAll(it) }
        val extracted = ExtractedMedia(
            sourceUrl = urlStr,
            title = name,
            uploaderName = "Local file",
            uploaderAvatarUrl = null,
            subscriberCount = -1L,
            thumbnailUrl = null,
            descriptionText = "",
            viewCount = -1L,
            likeCount = -1L,
            publishedText = "",
            durationSec = 0L,
            videoStreamUrl = urlStr,
            audioStreamUrl = null,
            hlsUrl = null,
            isLive = false,
            captionTracks = emptyList(),
            chapters = emptyList(),
            relatedVideos = emptyList()
        )
        sessionStore.upsertRecent(
            RecentVideoEntry(
                videoKey = vKey,
                url = urlStr,
                title = name,
                uploaderName = "Local file",
                lastPositionMs = cachedMeta?.lastPositionMs ?: 0L,
                isLocalFile = true
            )
        )
        _ui.update {
            it.copy(
                videoKey = vKey,
                media = extracted,
                isLocalFile = true,
                loadingMedia = false,
                errorMsg = null,
                userWantsPlaying = true,
                cues = cachedMeta?.cues.orEmpty(),
                cutSegments = cachedMeta?.cuts.orEmpty(),
                selectedTrack = null,
                captionsOff = cachedMeta?.cues.isNullOrEmpty(),
                translatedVersion = it.translatedVersion + 1
            )
        }
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        if ((cachedMeta?.lastPositionMs ?: 0L) > 1500L) exoPlayer.seekTo(cachedMeta!!.lastPositionMs)
        exoPlayer.playWhenReady = true
        ensureForegroundService()
    }

    fun loadTrack(track: ExtractedCaptionTrack, useTlangTarget: String? = null, clearExisting: Boolean = true) {
        _ui.update { it.copy(selectedTrack = track, captionsOff = false, activeCueIdx = -1) }
        voskBridge.stop()
        scope.launch {
            NewPipeYouTubeEngine.fetchCues(track, tlangCode = useTlangTarget)
                .onSuccess { list ->
                    if (clearExisting) translatedMap.clear()
                    _ui.update { it.copy(cues = list, translatedVersion = it.translatedVersion + 1) }
                    persistSnapshot()
                }
        }
    }

    fun setExternalCues(list: List<SubtitleCue>, uriStr: String) {
        translatedMap.clear()
        _ui.update {
            it.copy(
                cues = list,
                captionsOff = false,
                selectedTrack = ExtractedCaptionTrack("local", "und", "External file", false, true, false, uriStr, "LOCAL"),
                translatedVersion = it.translatedVersion + 1
            )
        }
        persistSnapshot()
    }

    fun setCaptionsOff(off: Boolean) {
        _ui.update { it.copy(captionsOff = off) }
        if (off) voskBridge.stop()
    }

    fun toggleAudioOnly() {
        val st = _ui.value
        val m = st.media ?: return
        val next = !st.audioOnly
        val url = if (next) m.audioStreamUrl ?: m.hlsUrl ?: m.videoStreamUrl else m.bestPlayableUrl
        if (url != null) {
            val pos = exoPlayer.currentPosition
            val keepPlay = st.userWantsPlaying
            _ui.update { it.copy(audioOnly = next) }
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
            exoPlayer.prepare()
            exoPlayer.seekTo(pos)
            exoPlayer.playWhenReady = keepPlay
        }
    }

    fun playPauseToggle() {
        if (exoPlayer.isPlaying || pausedByDubHold) {
            pausedByDubHold = false
            dubController.stopPlayback()
            exoPlayer.pause()
            _ui.update { it.copy(userWantsPlaying = false) }
        } else {
            _ui.update { it.copy(userWantsPlaying = true) }
            exoPlayer.play()
            ensureForegroundService()
        }
    }

    fun seekTo(targetMs: Long) {
        val clamped = targetMs.coerceIn(0L, _ui.value.durationMs.coerceAtLeast(targetMs.coerceAtLeast(0L)))
        pausedByDubHold = false
        skipMachine.onUserSeekedTo(clamped, _ui.value.cutSegments)
        dubController.resetCueCursor()
        exoPlayer.seekTo(clamped)
        _ui.update { it.copy(positionMs = clamped) }
    }

    fun updateCutSegments(segments: List<CutSegment>) {
        _ui.update { it.copy(cutSegments = segments) }
        persistSnapshot()
    }

    fun clearActiveVideoAndStop() {
        persistSnapshot()
        pausedByDubHold = false
        voskBridge.stop()
        dubController.stopPlayback()
        exoPlayer.stop()
        stopForegroundService()
        _ui.value = StudioUiSnapshot()
        sessionStore.saveActiveState(ActiveAppState(lastScreen = "PLAYER", lastVideoUrl = ""))
    }

    fun clearLiveVoskTranslated(txt: String) {
        _ui.update { it.copy(liveVoskTranslated = txt) }
    }

    fun setVoskEnabled(enabled: Boolean, sourceLang: String): Boolean {
        if (!enabled) {
            voskBridge.stop()
            return true
        }
        val dir = bestVoskDirProvider(sourceLang) ?: return false
        scope.launch {
            withContext(Dispatchers.IO) { voskBridge.start(dir) }
        }
        return true
    }

    fun clearSkippedBanner() {
        _ui.update { it.copy(skippedBanner = null) }
    }

    fun persistSnapshot() {
        val st = _ui.value
        val m = st.media ?: return
        if (st.videoKey.isBlank()) return
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val durSec = if (st.durationMs > 0L) st.durationMs / 1000L else m.durationSec
        sessionStore.updateRecentPosition(st.videoKey, pos, durSec)
        sessionStore.saveMeta(st.videoKey, pos, st.cues, translatedMap.toMap(), st.cutSegments)
    }

    private fun showSkippedBanner(seg: CutSegment) {
        _ui.update { it.copy(skippedBanner = seg) }
        bannerClearJob?.cancel()
        bannerClearJob = scope.launch {
            delay(3800L)
            _ui.update { it.copy(skippedBanner = null) }
        }
    }

    private fun ensureForegroundService() {
        runCatching {
            val intent = Intent(context, StudioPlaybackService::class.java).apply {
                action = StudioPlaybackService.ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopForegroundService() {
        runCatching {
            context.stopService(Intent(context, StudioPlaybackService::class.java))
        }
    }

    fun release() {
        persistSnapshot()
        voskBridge.stop()
        stopForegroundService()
        exoPlayer.release()
    }
}
