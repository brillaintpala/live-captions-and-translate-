package com.voxlive.captions.ui.screens

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.voxlive.captions.VoxLiveApp
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.CaptionSegment
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.data.model.TranscriptSession
import com.voxlive.captions.data.storage.ActiveAppState
import com.voxlive.captions.data.storage.RecentVideoEntry
import com.voxlive.captions.data.storage.VideoSessionStore
import com.voxlive.captions.engine.ai.BlueSkipStateMachine
import com.voxlive.captions.engine.ai.CutSegment
import com.voxlive.captions.engine.ai.LectureCutterEngine
import com.voxlive.captions.engine.ai.NvidiaNimClient
import com.voxlive.captions.engine.ffmpeg.FFmpegStudioEngine
import com.voxlive.captions.engine.text.ExportFormat
import com.voxlive.captions.engine.youtube.ExoPlayerVoskBridge
import com.voxlive.captions.engine.youtube.ExtractedCaptionTrack
import com.voxlive.captions.engine.youtube.ExtractedMedia
import com.voxlive.captions.engine.youtube.NewPipeYouTubeEngine
import com.voxlive.captions.engine.youtube.SubtitleCue
import com.voxlive.captions.engine.youtube.SubtitleParser
import com.voxlive.captions.ui.components.LanguagePickerSheet
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.LucideIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Clean, distraction-free Paste-Link-Only Video Dub & Lecture Cut Studio (v1.6.0).
 * - NO YouTube feed, NO Trending, NO Search clutter, NO comments/related bloat!
 * - Paste any YouTube / Shorts / PeerTube link (or pick a Local File) + Recent Videos list
 * - Persistent across app restarts: remembers active video, exact timestamp, captions,
 *   translations, BLUE cuts, and ALL pre-dubbed WAV clips (via VoxLiveApp singleton!)
 * - AI Dub & Lecture Cut are impossible to miss: pinned 2×2 Studio Action Grid + Player Top Overlay + CC menu
 */
@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubePlayerScreen(
    initialUrl: String,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenModelsVoices: () -> Unit = {},
    onSwitchToOverlayFallback: (AudioSourceMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val settings by viewModel.settings.collectAsState()
    val latestSettings by rememberUpdatedState(settings)
    val mlKitDownloaded by viewModel.mlKitDownloaded.collectAsState()

    // App-wide persistent singletons (survive closing/backgrounding/rotating app!)
    val app = remember { context.applicationContext as VoxLiveApp }
    val playerManager = app.studioPlayerManager
    val exoPlayer = playerManager.exoPlayer
    val voskBridge = playerManager.voskBridge
    val skipMachine = playerManager.skipMachine
    val translatedMap = playerManager.translatedMap
    val ffmpegEngine = app.ffmpegStudioEngine
    val voicePackManager = app.voicePackManager
    val dubController = app.aiDubController
    val sessionStore = app.videoSessionStore

    val studioUi by playerManager.ui.collectAsState()
    val voskState by voskBridge.state.collectAsState()
    val ffmpegState by ffmpegEngine.state.collectAsState()
    val installedVoicePacks by voicePackManager.installedIds.collectAsState()
    val voiceDownloads by voicePackManager.downloads.collectAsState()
    val dubState by dubController.state.collectAsState()
    val recentVideos by sessionStore.recents.collectAsState()

    // Reactive aliases from app-wide StudioPlayerManager
    val currentVideoKey = studioUi.videoKey
    val media = studioUi.media
    val isLocalFile = studioUi.isLocalFile
    val loadingMedia = studioUi.loadingMedia
    val errorMsg = studioUi.errorMsg
    val isPlaying = studioUi.isPlaying
    val isBuffering = studioUi.isBuffering
    val positionMs = studioUi.positionMs
    val durationMs = studioUi.durationMs
    val audioOnly = studioUi.audioOnly
    val captionsOff = studioUi.captionsOff
    val selectedTrack = studioUi.selectedTrack
    val cues = studioUi.cues
    val activeCueIdx = studioUi.activeCueIdx
    val cutSegments = studioUi.cutSegments
    val skippedBanner = studioUi.skippedBanner
    val liveVoskTranslated = studioUi.liveVoskTranslated

    // Local UI-only state
    var linkInput by remember { mutableStateOf(initialUrl.ifBlank { media?.sourceUrl.orEmpty() }) }
    var localErrorOverride by remember { mutableStateOf<String?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var lastControlTapMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Gesture overlays
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var seekingByUser by remember { mutableStateOf(false) }
    var seekSliderFrac by remember { mutableFloatStateOf(0f) }

    // Drag subtitle state
    var draggingSub by remember { mutableStateOf(false) }
    var dragOffsetX by remember { mutableFloatStateOf(settings.ytSubOffsetX) }
    var dragOffsetY by remember { mutableFloatStateOf(settings.ytSubOffsetY) }
    LaunchedEffect(settings.ytSubOffsetX, settings.ytSubOffsetY, draggingSub) {
        if (!draggingSub) {
            dragOffsetX = settings.ytSubOffsetX
            dragOffsetY = settings.ytSubOffsetY
        }
    }

    // Bottom sheets
    var showCcSheet by remember { mutableStateOf(false) }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    var customizeTab by remember { mutableIntStateOf(0) }
    var showTranscriptSheet by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showAiDubSheet by remember { mutableStateOf(false) }
    var showLectureCutSheet by remember { mutableStateOf(false) }
    var analyzingCuts by remember { mutableStateOf(false) }
    var analyzeStatus by remember { mutableStateOf("") }

    fun showControls() {
        controlsVisible = true
        lastControlTapMs = System.currentTimeMillis()
    }

    fun persistCurrentSnapshot() = playerManager.persistSnapshot()

    fun loadTrack(track: ExtractedCaptionTrack, useTlangTarget: String? = null, clearExisting: Boolean = true) {
        if (latestSettings.ytVoskFallbackEnabled) {
            voskBridge.stop()
            viewModel.updateSettings { it.copy(ytVoskFallbackEnabled = false) }
        }
        playerManager.loadTrack(track, useTlangTarget, clearExisting)
    }

    fun openVideo(rawUrl: String, isRetry: Boolean = false, resumeOverrideMs: Long? = null) {
        val trimmed = SubtitleParser.extractUrl(rawUrl) ?: rawUrl.trim()
        if (trimmed.isEmpty()) {
            viewModel.notify("Paste a valid video link first")
            return
        }
        linkInput = trimmed
        localErrorOverride = null
        analyzeStatus = ""
        playerManager.openVideo(trimmed, isRetry = isRetry, resumeOverrideMs = resumeOverrideMs)
        showControls()
    }

    fun openLocalUri(uri: Uri) {
        localErrorOverride = null
        analyzeStatus = ""
        playerManager.openLocalUri(uri)
        showControls()
    }

    val localMediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) openLocalUri(uri)
    }

    val subtitleFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    }.map { SubtitleParser.parse(it) }
                }
                parsed.onSuccess { list ->
                    if (list.isEmpty()) viewModel.notify("No cues found in file")
                    else {
                        playerManager.setExternalCues(list, uri.toString())
                        viewModel.notify("Loaded ${list.size} subtitle lines")
                    }
                }.onFailure { viewModel.notify("Failed to read subtitle file") }
            }
        }
    }

    // Resume last video automatically (skipped seamlessly if already streaming in background!)
    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank()) {
            if (initialUrl.startsWith("content://")) openLocalUri(Uri.parse(initialUrl))
            else openVideo(initialUrl)
        }
    }

    // ExoPlayer -> Vosk live bridge
    LaunchedEffect(settings.ytVoskFallbackEnabled, settings.sourceLang, media != null) {
        if (settings.ytVoskFallbackEnabled && media != null) {
            val ok = playerManager.setVoskEnabled(true, settings.sourceLang)
            if (!ok) {
                viewModel.notify("Download a Vosk model in Models tab first")
                viewModel.updateSettings { it.copy(ytVoskFallbackEnabled = false) }
            }
        } else {
            playerManager.setVoskEnabled(false, settings.sourceLang)
        }
    }

    LaunchedEffect(voskState.finalText, voskState.partialText, settings.ytTranslateMode, settings.targetLang) {
        if (!settings.ytVoskFallbackEnabled || settings.ytTranslateMode == "OFF") {
            playerManager.clearLiveVoskTranslated("")
            return@LaunchedEffect
        }
        val text = voskState.finalText.ifBlank { voskState.partialText }
        if (text.length < 4) return@LaunchedEffect
        if (voskState.partialText.isNotBlank() && voskState.finalText.isBlank()) delay(550L)
        playerManager.clearLiveVoskTranslated(viewModel.translateDirectText(text, settings.sourceLang, settings.targetLang))
    }

    // Auto-hide controls after 3.5s
    LaunchedEffect(controlsVisible, isPlaying, lastControlTapMs) {
        if (controlsVisible && isPlaying) {
            delay(3500L)
            controlsVisible = false
        }
    }

    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(950L)
            gestureHudText = null
        }
    }

    LaunchedEffect(settings.ytTranslateMode, settings.targetLang) {
        val track = selectedTrack
        if (!captionsOff && track != null && track.id != "local" && settings.ytTranslateMode == "YT_TLANG") {
            translatedMap.clear()
            loadTrack(track, useTlangTarget = settings.targetLang)
        }
    }

    fun toggleFullscreen() {
        val next = !isFullscreen
        isFullscreen = next
        activity?.requestedOrientation = if (next) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    fun closeWatchReturnToPaste() {
        playerManager.clearActiveVideoAndStop()
        localErrorOverride = null
    }

    fun buildSessionSnapshot(): TranscriptSession? {
        val m = media ?: return null
        if (cues.isEmpty()) return null
        val srcLang = selectedTrack?.languageTag?.removeSuffix("-orig") ?: settings.sourceLang
        val tgtLang = settings.targetLang
        val baseTime = System.currentTimeMillis()
        return TranscriptSession(
            title = m.title.take(48),
            createdAtMs = baseTime,
            updatedAtMs = baseTime,
            sourceLang = srcLang,
            targetLang = tgtLang,
            audioSource = AudioSourceMode.INTERNAL_AUDIO,
            segments = cues.map { cue ->
                CaptionSegment(
                    id = "yt_${cue.index}",
                    originalText = cue.text,
                    translatedText = translatedMap["$tgtLang|${cue.index}"].orEmpty(),
                    sourceLang = srcLang,
                    targetLang = tgtLang,
                    timestampMs = baseTime + cue.startMs,
                    durationMs = (cue.endMs - cue.startMs).coerceAtLeast(800L),
                    speaker = m.uploaderName.ifBlank { "Video" }
                )
            }
        )
    }

    val activeCue = if (!captionsOff && !settings.ytVoskFallbackEnabled) cues.getOrNull(activeCueIdx) else null
    val displayOrigText = when {
        settings.ytVoskFallbackEnabled -> voskState.partialText.ifBlank { voskState.finalText }
        else -> activeCue?.text.orEmpty()
    }
    val displayTransText = when {
        settings.ytVoskFallbackEnabled && settings.ytTranslateMode != "OFF" -> liveVoskTranslated
        settings.ytTranslateMode == "YT_TLANG" || settings.ytTranslateMode == "OFF" -> ""
        activeCue != null -> translatedMap["${settings.targetLang}|${activeCue.index}"].orEmpty()
        else -> ""
    }

    val subLiftForControls by animateDpAsState(if (controlsVisible) 44.dp else 6.dp, label = "subLift")
    val subColor = parseYtColor(settings.ytSubTextColorHex, Color.White)
    val origColor = parseYtColor(settings.ytSubOriginalColorHex, Color(0xFFD4D4D8))
    val subShadow = if (settings.ytSubShadow) Shadow(Color.Black.copy(0.92f), Offset(0f, 1.5f), 4f) else null
    val textAlign = when (settings.ytSubAlign) {
        "LEFT" -> TextAlign.Start; "RIGHT" -> TextAlign.End; else -> TextAlign.Center
    }
    val colAlign = when (settings.ytSubAlign) {
        "LEFT" -> Alignment.Start; "RIGHT" -> Alignment.End; else -> Alignment.CenterHorizontally
    }
    val activeCutsCount = cutSegments.count { it.isCut }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else YtColors.Bg)
    ) {
        // ===== CLEAN HEADER (NO FEED, NO SEARCH CLUTTER) =====
        if (!isFullscreen && media == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(38.dp)) {
                    Icon(LucideIcons.ArrowLeft, "Back", tint = YtColors.TextPrimary, modifier = Modifier.size(20.dp))
                }
                Text(
                    "Video Dub Studio",
                    color = YtColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = YtColors.Pill,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenModelsVoices)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(LucideIcons.Sparkles, null, tint = YtColors.Blue, modifier = Modifier.size(13.dp))
                        Text("AI Voices", color = YtColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        // ===== WATCH MODE: 16:9 PLAYER =====
        if (media != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isFullscreen) Modifier.weight(1f) else Modifier.aspectRatio(16f / 9f))
                    .background(Color.Black)
            ) {
                val frameW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val frameH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val resizeInt = when (settings.ytResizeMode) {
                    "FILL" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    "ZOOM" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }

                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            resizeMode = resizeInt
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { pv ->
                        if (pv.player !== exoPlayer) pv.player = exoPlayer
                        pv.resizeMode = resizeInt
                    },
                    onRelease = { pv -> pv.player = null },
                    modifier = Modifier.fillMaxSize()
                )

                // Tap & swipe gesture layer
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(exoPlayer) {
                            detectTapGestures(
                                onTap = {
                                    if (controlsVisible) controlsVisible = false else showControls()
                                },
                                onDoubleTap = { offset ->
                                    val delta = if (offset.x < frameW * 0.5f) -10_000L else 10_000L
                                    playerManager.seekTo(exoPlayer.currentPosition + delta)
                                    gestureHudText = if (delta < 0) "-10s" else "+10s"
                                }
                            )
                        }
                        .pointerInput(frameW, frameH) {
                            var startX = 0f
                            var startY = 0f
                            var mode = 0
                            var initialSeek = 0L
                            var initialVol = 0
                            var initialBright = 0.5f
                            detectDragGestures(
                                onDragStart = { pos ->
                                    startX = pos.x; startY = pos.y; mode = 0
                                    initialSeek = exoPlayer.currentPosition
                                    initialVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    initialBright = activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                                },
                                onDrag = { change, _ ->
                                    val dx = change.position.x - startX
                                    val dy = change.position.y - startY
                                    if (mode == 0 && (abs(dx) > 22f || abs(dy) > 22f)) {
                                        mode = if (abs(dx) > abs(dy)) 3 else if (startX < frameW * 0.5f) 1 else 2
                                    }
                                    when (mode) {
                                        1 -> {
                                            change.consume()
                                            val b = (initialBright - dy / (frameH * 0.9f)).coerceIn(0.05f, 1f)
                                            activity?.window?.let { w ->
                                                val lp = w.attributes; lp.screenBrightness = b; w.attributes = lp
                                            }
                                            gestureHudText = "Brightness ${(b * 100).roundToInt()}%"
                                        }
                                        2 -> {
                                            change.consume()
                                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                            val v = (initialVol - (dy / (frameH * 0.8f)) * maxVol).roundToInt().coerceIn(0, maxVol)
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                                            gestureHudText = "Volume ${(v * 100f / maxVol).roundToInt()}%"
                                        }
                                        3 -> {
                                            if (durationMs > 0L) {
                                                change.consume()
                                                val seekDelta = ((dx / frameW) * 90_000f).toLong()
                                                val target = (initialSeek + seekDelta).coerceIn(0L, durationMs)
                                                playerManager.seekTo(target)
                                                gestureHudText = "${NewPipeYouTubeEngine.formatDuration(target / 1000L)} (${if (seekDelta >= 0) "+" else ""}${seekDelta / 1000L}s)"
                                            }
                                        }
                                    }
                                }
                            )
                        }
                )

                // Overlay controls — AI Dub & Lecture Cut right in the top bar (works in portrait AND fullscreen!)
                androidx.compose.animation.AnimatedVisibility(
                    visible = controlsVisible,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(0.72f), Color.Black.copy(0.18f), Color.Black.copy(0.78f))
                                )
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { if (isFullscreen) toggleFullscreen() else closeWatchReturnToPaste() },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(LucideIcons.ChevronDown, "Back", tint = Color.White, modifier = Modifier.size(21.dp))
                            }
                            if (isFullscreen) {
                                Text(
                                    media!!.title,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                            // Quick AI Dub pill right on player!
                            Surface(
                                color = if (settings.ytDubEnabled) YtColors.Blue else Color.Black.copy(0.55f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showAiDubSheet = true; showControls() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        LucideIcons.Sparkles,
                                        null,
                                        tint = if (settings.ytDubEnabled) Color(0xFF0F0F0F) else Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        "Dub",
                                        color = if (settings.ytDubEnabled) Color(0xFF0F0F0F) else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            // Quick Lecture Cut pill right on player!
                            Surface(
                                color = if (settings.ytCutEnabled && activeCutsCount > 0) YtColors.Blue else Color.Black.copy(0.55f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { showLectureCutSheet = true; showControls() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        LucideIcons.Scissors,
                                        null,
                                        tint = if (settings.ytCutEnabled && activeCutsCount > 0) Color(0xFF0F0F0F) else Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        if (activeCutsCount > 0) "Cut $activeCutsCount" else "Cut",
                                        color = if (settings.ytCutEnabled && activeCutsCount > 0) Color(0xFF0F0F0F) else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showCcSheet = true; showControls() }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(LucideIcons.Captions, "CC", tint = Color.White, modifier = Modifier.size(19.dp))
                                if (!captionsOff || settings.ytVoskFallbackEnabled) {
                                    Box(Modifier.width(16.dp).height(2.dp).background(YtColors.Red, RoundedCornerShape(1.dp)))
                                }
                            }
                            IconButton(onClick = { showCustomizeSheet = true; showControls() }, modifier = Modifier.size(32.dp)) {
                                Icon(LucideIcons.Settings, "Settings", tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                        }

                        // Center transport
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(26.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(0.45f)).clickable {
                                    playerManager.seekTo(exoPlayer.currentPosition - 10_000L); showControls()
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(LucideIcons.RotateCcw, "-10s", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            Box(
                                modifier = Modifier.size(54.dp).clip(CircleShape).background(Color.Black.copy(0.55f)).clickable {
                                    playerManager.playPauseToggle()
                                    showControls()
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isBuffering) {
                                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp, color = Color.White)
                                } else {
                                    Icon(if (studioUi.userWantsPlaying) LucideIcons.Pause else LucideIcons.Play, "Play", tint = Color.White, modifier = Modifier.size(26.dp))
                                }
                            }
                            Box(
                                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(0.45f)).clickable {
                                    playerManager.seekTo(exoPlayer.currentPosition + 10_000L); showControls()
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(LucideIcons.RotateCw, "+10s", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }

                        // Bottom seekbar + BLUE non-lecture segments
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${NewPipeYouTubeEngine.formatDuration(positionMs / 1000L)} / ${if (durationMs > 0L) NewPipeYouTubeEngine.formatDuration(durationMs / 1000L) else "LIVE"}",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Box(
                                modifier = Modifier.weight(1f).padding(horizontal = 6.dp).height(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (settings.ytShowBlueSegments && durationMs > 0L && cutSegments.any { it.isCut }) {
                                    Canvas(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(4.dp)) {
                                        val w = size.width
                                        val h = size.height
                                        cutSegments.filter { it.isCut }.forEach { seg ->
                                            val sx = (seg.startMs.toFloat() / durationMs).coerceIn(0f, 1f) * w
                                            val ex = (seg.endMs.toFloat() / durationMs).coerceIn(0f, 1f) * w
                                            drawRect(color = YtColors.Blue, topLeft = Offset(sx, 0f), size = Size((ex - sx).coerceAtLeast(3f), h))
                                        }
                                    }
                                }
                                Slider(
                                    value = if (seekingByUser) seekSliderFrac else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                                    onValueChange = { f -> seekingByUser = true; seekSliderFrac = f; showControls() },
                                    onValueChangeFinished = {
                                        if (durationMs > 0L) {
                                            playerManager.seekTo((seekSliderFrac * durationMs).toLong())
                                        }
                                        seekingByUser = false
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = YtColors.Red,
                                        activeTrackColor = YtColors.Red,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(24.dp)
                                )
                            }
                            IconButton(onClick = { toggleFullscreen() }, modifier = Modifier.size(32.dp)) {
                                Icon(if (isFullscreen) LucideIcons.Minimize2 else LucideIcons.Maximize2, "Fullscreen", tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }

                // Thin hidden progress bar + BLUE cuts
                if (!controlsVisible && durationMs > 0L) {
                    val frac = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(0.25f))) {
                        Box(Modifier.fillMaxWidth(frac).height(3.dp).background(YtColors.Red))
                        if (settings.ytShowBlueSegments && cutSegments.any { it.isCut }) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                cutSegments.filter { it.isCut }.forEach { seg ->
                                    val sx = (seg.startMs.toFloat() / durationMs).coerceIn(0f, 1f) * w
                                    val ex = (seg.endMs.toFloat() / durationMs).coerceIn(0f, 1f) * w
                                    drawRect(color = YtColors.Blue, topLeft = Offset(sx, 0f), size = Size((ex - sx).coerceAtLeast(3f), h))
                                }
                            }
                        }
                    }
                }

                skippedBanner?.let { seg ->
                    Surface(
                        color = Color(0xE6132840),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, YtColors.Blue, RoundedCornerShape(16.dp))
                            .clickable {
                                val backMs = (seg.startMs + 80L).coerceAtLeast(0L)
                                playerManager.seekTo(backMs)
                                playerManager.clearSkippedBanner()
                            }
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(LucideIcons.FastForward, null, tint = YtColors.Blue, modifier = Modifier.size(14.dp))
                            Text("Skipped: ${seg.label} · Tap to watch", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                gestureHudText?.let { txt ->
                    Surface(color = Color.Black.copy(0.75f), shape = RoundedCornerShape(8.dp), modifier = Modifier.align(Alignment.Center)) {
                        Text(txt, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }

                // Draggable bilingual subtitles
                val hasSub = (settings.ytSubShowOriginal && displayOrigText.isNotBlank()) ||
                    (settings.ytSubShowTranslated && displayTransText.isNotBlank())
                if (hasSub) {
                    val curOffX = if (draggingSub) dragOffsetX else settings.ytSubOffsetX
                    val curOffY = if (draggingSub) dragOffsetY else settings.ytSubOffsetY
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = subLiftForControls)
                            .offset { IntOffset((curOffX * frameW).roundToInt(), (curOffY * frameH).roundToInt()) }
                            .widthIn(max = maxWidth * (settings.ytSubWidthPct.coerceIn(45, 98) / 100f))
                            .then(
                                if (!settings.ytSubLocked) {
                                    Modifier
                                        .pointerInput(Unit) {
                                            detectTapGestures(onDoubleTap = {
                                                dragOffsetX = 0f; dragOffsetY = 0f
                                                viewModel.updateSettings { it.copy(ytSubOffsetX = 0f, ytSubOffsetY = 0f) }
                                                viewModel.notify("Subtitle centered")
                                            })
                                        }
                                        .pointerInput(frameW, frameH) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    draggingSub = true
                                                    dragOffsetX = latestSettings.ytSubOffsetX
                                                    dragOffsetY = latestSettings.ytSubOffsetY
                                                },
                                                onDrag = { change, drag ->
                                                    change.consume()
                                                    val rx = dragOffsetX + drag.x / frameW
                                                    dragOffsetX = if (abs(rx) < 0.025f) 0f else rx.coerceIn(-0.42f, 0.42f)
                                                    dragOffsetY = (dragOffsetY + drag.y / frameH).coerceIn(-0.80f, 0.02f)
                                                },
                                                onDragEnd = {
                                                    draggingSub = false
                                                    val fx = dragOffsetX; val fy = dragOffsetY
                                                    viewModel.updateSettings { it.copy(ytSubOffsetX = fx, ytSubOffsetY = fy) }
                                                },
                                                onDragCancel = { draggingSub = false }
                                            )
                                        }
                                } else Modifier
                            )
                            .background(
                                if (settings.ytSubBgOpacity > 0.01f) Color.Black.copy(settings.ytSubBgOpacity) else Color.Transparent,
                                RoundedCornerShape(settings.ytSubCornerRadius.dp)
                            )
                            .then(if (draggingSub) Modifier.border(1.dp, Color.White.copy(0.75f), RoundedCornerShape(settings.ytSubCornerRadius.dp)) else Modifier)
                            .padding(horizontal = settings.ytSubPaddingH.dp, vertical = (settings.ytSubPaddingH / 2).coerceIn(2, 7).dp),
                        horizontalAlignment = colAlign
                    ) {
                        if (settings.ytSubShowOriginal && displayOrigText.isNotBlank()) {
                            Text(
                                text = displayOrigText,
                                style = TextStyle(
                                    fontSize = (settings.ytSubFontSizeSp - 2f).coerceAtLeast(8f).sp,
                                    lineHeight = ((settings.ytSubFontSizeSp - 2f).coerceAtLeast(8f) + settings.ytSubLineSpacingSp + 2f).sp,
                                    color = origColor,
                                    shadow = subShadow
                                ),
                                textAlign = textAlign,
                                maxLines = settings.ytSubMaxLines,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (settings.ytSubShowTranslated && displayTransText.isNotBlank()) {
                            Text(
                                text = displayTransText,
                                style = TextStyle(
                                    fontSize = settings.ytSubFontSizeSp.coerceIn(8.5f, 24f).sp,
                                    lineHeight = (settings.ytSubFontSizeSp.coerceIn(8.5f, 24f) + settings.ytSubLineSpacingSp + 2.5f).sp,
                                    fontWeight = if (settings.ytSubBold) FontWeight.SemiBold else FontWeight.Medium,
                                    color = subColor,
                                    shadow = subShadow
                                ),
                                textAlign = textAlign,
                                maxLines = settings.ytSubMaxLines,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // ===== BELOW PLAYER: CLEAN STUDIO CONTROLS OR PASTE-LINK-ONLY LANDING =====
        if (!isFullscreen) {
            if (media != null) {
                val m = media!!
                val savedMs = cutSegments.filter { it.isCut }.sumOf { it.durationMs }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().background(YtColors.Bg),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    errorMsg?.let { err ->
                        item {
                            Surface(color = Color(0xFF2B1517), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(err, color = Color(0xFFFF8A8A), fontSize = 12.5.sp, modifier = Modifier.padding(11.dp))
                            }
                        }
                    }

                    // Clean title row + switch link button
                    item {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(m.title, color = YtColors.TextPrimary, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(
                                        m.uploaderName.takeIf { it.isNotBlank() },
                                        if (durationMs > 0L) NewPipeYouTubeEngine.formatDuration(durationMs / 1000L) else null,
                                        if (dubState.cachedClips > 0) "${dubState.cachedClips} dub clips saved" else null
                                    ).joinToString(" · "),
                                    color = YtColors.TextSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            Surface(
                                color = YtColors.Pill,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { closeWatchReturnToPaste() }
                            ) {
                                Text("New link", color = YtColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                            }
                        }
                    }

                    // Pinned 2x2 Studio Action Grid — IMPOSSIBLE TO MISS AI Dub & Lecture Cut!
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioBigTile(
                                    icon = LucideIcons.Sparkles,
                                    title = "AI Dubbing",
                                    subtitle = when {
                                        dubState.isBatchRunning -> "Pre-dubbing ${dubState.batchDone}/${dubState.batchTotal}…"
                                        settings.ytDubEnabled -> "ON · ${dubState.activeProvider.ifBlank { settings.ytDubProvider }}"
                                        dubState.cachedClips > 0 -> "${dubState.cachedClips} clips saved"
                                        else -> "NVIDIA / Offline AI voice"
                                    },
                                    active = settings.ytDubEnabled || dubState.isBatchRunning,
                                    modifier = Modifier.weight(1f),
                                    onClick = { showAiDubSheet = true }
                                )
                                StudioBigTile(
                                    icon = LucideIcons.Scissors,
                                    title = "Lecture Cut",
                                    subtitle = when {
                                        activeCutsCount > 0 -> "$activeCutsCount BLUE · -${NewPipeYouTubeEngine.formatDuration(savedMs / 1000L)}"
                                        settings.ytCutEnabled -> "Auto-skip armed"
                                        else -> "Skip banter & silence"
                                    },
                                    active = settings.ytCutEnabled && activeCutsCount > 0,
                                    modifier = Modifier.weight(1f),
                                    onClick = { showLectureCutSheet = true }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StudioBigTile(
                                    icon = LucideIcons.Captions,
                                    title = "Captions (CC)",
                                    subtitle = when {
                                        settings.ytVoskFallbackEnabled -> "Live Vosk audio"
                                        captionsOff -> "Off · tap to pick"
                                        else -> "To ${LanguageCatalog.findByCode(settings.targetLang).name.substringBefore(" (")}"
                                    },
                                    active = !captionsOff || settings.ytVoskFallbackEnabled,
                                    modifier = Modifier.weight(1f),
                                    onClick = { showCcSheet = true }
                                )
                                StudioBigTile(
                                    icon = LucideIcons.Clapperboard,
                                    title = "FFmpeg Export",
                                    subtitle = if (ffmpegState.isRunning) "${(ffmpegState.progress * 100).roundToInt()}% running…" else "Clean MP4 · Dub M4A · WAV",
                                    active = ffmpegState.isRunning,
                                    modifier = Modifier.weight(1f),
                                    onClick = { showLectureCutSheet = true }
                                )
                            }
                        }
                    }

                    // Active pre-dub progress bar right on main watch screen!
                    if (dubState.isBatchRunning) {
                        item {
                            Surface(color = Color(0xFF132234), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(dubState.statusLabel, color = YtColors.Blue, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        Text("Stop", color = Color(0xFFFF8A8A), fontSize = 11.5.sp, modifier = Modifier.clickable { dubController.cancelBatchDub() })
                                    }
                                    LinearProgressIndicator(
                                        progress = { dubState.batchProgress.coerceIn(0f, 1f) },
                                        color = YtColors.Blue,
                                        trackColor = YtColors.Pill,
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                        }
                    }

                    // Compact secondary tool strip
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            YtActionPill("Transcript", LucideIcons.ListVideo) { showTranscriptSheet = true }
                            YtActionPill(if (audioOnly) "Audio only" else "Video", if (audioOnly) LucideIcons.Headphones else LucideIcons.Tv, active = audioOnly) {
                                playerManager.toggleAudioOnly()
                            }
                            YtActionPill("${String.format(Locale.US, "%.2f", settings.ytPlaybackSpeed).trimEnd('0').trimEnd('.')}x", LucideIcons.Gauge) {
                                customizeTab = 2; showCustomizeSheet = true
                            }
                            YtActionPill("Loop", LucideIcons.Repeat, active = settings.ytRepeatVideo) {
                                viewModel.updateSettings { it.copy(ytRepeatVideo = !it.ytRepeatVideo) }
                            }
                            YtActionPill("Load .SRT", LucideIcons.FileText) { subtitleFileLauncher.launch(arrayOf("*/*")) }
                            YtActionPill("Export", LucideIcons.Download) {
                                if (cues.isEmpty()) viewModel.notify("No captions to export")
                                else showExportSheet = true
                            }
                            YtActionPill("Save", LucideIcons.Save) {
                                buildSessionSnapshot()?.let(viewModel::saveSession)
                                    ?: viewModel.notify("No caption lines to save yet")
                            }
                            YtActionPill("Share", LucideIcons.Share2) {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, m.sourceUrl)
                                }
                                context.startActivity(Intent.createChooser(share, "Share video link"))
                            }
                        }
                    }

                    // Chapters strip (only when video provides chapters)
                    if (m.chapters.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Chapters", color = YtColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    m.chapters.forEach { ch ->
                                        Surface(
                                            color = YtColors.Pill,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                                playerManager.seekTo(ch.startMs)
                                            }
                                        ) {
                                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(NewPipeYouTubeEngine.formatDuration(ch.startMs / 1000L), color = YtColors.Blue, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                                Text(ch.title, color = YtColors.TextPrimary, fontSize = 11.5.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // ===== PASTE-LINK-ONLY STUDIO LANDING (NO FEED / NO TRENDING / NO JUNK!) =====
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            color = YtColors.Surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, YtColors.Divider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Paste a video link", color = YtColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "YouTube, Shorts, PeerTube, or open a local file. Pre-dubs, captions & BLUE cuts stay saved when you close the app.",
                                        color = YtColors.TextSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .background(YtColors.Bg, RoundedCornerShape(10.dp))
                                        .border(1.dp, Color(0xFF333333), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(LucideIcons.Link, null, tint = YtColors.TextSecondary, modifier = Modifier.size(17.dp))
                                    BasicTextField(
                                        value = linkInput,
                                        onValueChange = { linkInput = it; localErrorOverride = null },
                                        singleLine = true,
                                        textStyle = TextStyle(color = YtColors.TextPrimary, fontSize = 13.5.sp),
                                        cursorBrush = SolidColor(YtColors.Blue),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(onGo = { openVideo(linkInput) }),
                                        modifier = Modifier.weight(1f),
                                        decorationBox = { inner ->
                                            if (linkInput.isEmpty()) {
                                                Text("https://youtu.be/...", color = YtColors.TextSecondary, fontSize = 13.5.sp)
                                            }
                                            inner()
                                        }
                                    )
                                    if (linkInput.isNotEmpty()) {
                                        Icon(
                                            LucideIcons.X,
                                            "Clear",
                                            tint = YtColors.TextSecondary,
                                            modifier = Modifier.size(17.dp).clickable { linkInput = ""; localErrorOverride = null }
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    // 1-tap Paste & Open!
                                    Surface(
                                        color = YtColors.Pill,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                val clip = cb.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                                val url = SubtitleParser.extractUrl(clip)
                                                if (url != null) openVideo(url)
                                                else {
                                                    linkInput = clip.trim()
                                                    viewModel.notify("No valid link in clipboard")
                                                }
                                            }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                            Icon(LucideIcons.ClipboardPaste, null, tint = YtColors.TextPrimary, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Paste", color = YtColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }

                                    // Primary Open button
                                    Surface(
                                        color = YtColors.Blue,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1.25f)
                                            .height(42.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(enabled = !loadingMedia) { openVideo(linkInput) }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                            if (loadingMedia) {
                                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF0F0F0F))
                                                Spacer(Modifier.width(8.dp))
                                                Text("Opening…", color = Color(0xFF0F0F0F), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            } else {
                                                Icon(LucideIcons.Play, null, tint = Color(0xFF0F0F0F), modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Open video", color = Color(0xFF0F0F0F), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }

                                errorMsg?.let { err ->
                                    Text(err, color = Color(0xFFFF8A8A), fontSize = 12.sp)
                                }

                                HorizontalDivider(color = YtColors.Divider)

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        color = YtColors.Bg,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, YtColors.Divider),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { localMediaLauncher.launch(arrayOf("video/*", "audio/*")) }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                            Icon(LucideIcons.FolderOpen, null, tint = YtColors.TextPrimary, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Local file", color = YtColors.TextPrimary, fontSize = 12.5.sp)
                                        }
                                    }
                                    Surface(
                                        color = YtColors.Bg,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, YtColors.Divider),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onSwitchToOverlayFallback(AudioSourceMode.MICROPHONE) }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                            Icon(LucideIcons.Mic, null, tint = YtColors.TextPrimary, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Mic overlay", color = YtColors.TextPrimary, fontSize = 12.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Recent pasted videos ONLY (resume exactly where you left off!)
                    if (recentVideos.isNotEmpty()) {
                        item {
                            Text("Recent (auto-saved)", color = YtColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp, start = 2.dp))
                        }
                        items(recentVideos, key = { it.videoKey }) { rec ->
                            val dubCount = remember(rec.videoKey, dubState.cachedClips) {
                                dubController.cachedCountForVideo(rec.videoKey)
                            }
                            Surface(
                                color = YtColors.Surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, YtColors.Divider),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (rec.isLocalFile) openLocalUri(Uri.parse(rec.url))
                                        else openVideo(rec.url, resumeOverrideMs = rec.lastPositionMs)
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier.size(34.dp).background(YtColors.Pill, RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(if (rec.isLocalFile) LucideIcons.FolderOpen else LucideIcons.Play, null, tint = YtColors.Blue, modifier = Modifier.size(16.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(rec.title, color = YtColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val meta = buildList {
                                                if (rec.lastPositionMs > 1500L) add("Resume ${NewPipeYouTubeEngine.formatDuration(rec.lastPositionMs / 1000L)}")
                                                if (rec.durationSec > 0L) add(NewPipeYouTubeEngine.formatDuration(rec.durationSec))
                                                if (dubCount > 0) add("Dub: $dubCount saved")
                                            }.joinToString(" · ").ifBlank { rec.uploaderName.ifBlank { "Tap to open" } }
                                            Text(meta, color = if (dubCount > 0) YtColors.Blue else YtColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        IconButton(onClick = {
                                            dubController.clearVideoCache(rec.videoKey)
                                            sessionStore.removeRecent(rec.videoKey)
                                        }, modifier = Modifier.size(30.dp)) {
                                            Icon(LucideIcons.X, "Remove", tint = YtColors.TextSecondary, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    if (rec.durationSec > 0L && rec.lastPositionMs > 1500L) {
                                        val frac = (rec.lastPositionMs.toFloat() / (rec.durationSec * 1000f)).coerceIn(0f, 1f)
                                        LinearProgressIndicator(
                                            progress = { frac },
                                            color = YtColors.Blue,
                                            trackColor = YtColors.Pill,
                                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ===== BOTTOM SHEETS =====
    if (showCcSheet) {
        ModalBottomSheet(onDismissRequest = { showCcSheet = false }, containerColor = YtColors.Surface, dragHandle = null) {
            YtCaptionsSheetContent(
                tracks = media?.captionTracks.orEmpty(),
                selectedTrack = selectedTrack,
                captionsOff = captionsOff,
                settings = settings,
                voskAvailable = viewModel.getBestVoskModelDir(settings.sourceLang) != null,
                onSelectOff = {
                    playerManager.setCaptionsOff(true)
                    viewModel.updateSettings { it.copy(ytVoskFallbackEnabled = false) }
                    showCcSheet = false
                },
                onSelectTrack = { track ->
                    val tlang = if (settings.ytTranslateMode == "YT_TLANG") settings.targetLang else null
                    loadTrack(track, useTlangTarget = tlang)
                    showCcSheet = false
                },
                onSelectTranslateMode = { mode ->
                    viewModel.updateSettings { it.copy(ytTranslateMode = mode) }
                    val t = selectedTrack
                    if (t != null && t.id != "local" && !captionsOff) {
                        if (mode == "YT_TLANG") loadTrack(t, useTlangTarget = settings.targetLang)
                        else if (settings.ytTranslateMode == "YT_TLANG") loadTrack(t, useTlangTarget = null)
                    }
                },
                onOpenTargetPicker = { showTargetPicker = true },
                onToggleVoskBridge = {
                    val next = !settings.ytVoskFallbackEnabled
                    if (next) playerManager.setCaptionsOff(true)
                    viewModel.updateSettings { it.copy(ytVoskFallbackEnabled = next) }
                },
                onPickExternalSubtitle = {
                    showCcSheet = false
                    subtitleFileLauncher.launch(arrayOf("*/*"))
                },
                onOpenStyleAndPosition = {
                    showCcSheet = false
                    customizeTab = 1
                    showCustomizeSheet = true
                },
                onOpenAiDub = {
                    showCcSheet = false
                    showAiDubSheet = true
                },
                onClose = { showCcSheet = false }
            )
        }
    }

    if (showCustomizeSheet) {
        ModalBottomSheet(onDismissRequest = { showCustomizeSheet = false }, containerColor = YtColors.Surface, dragHandle = null) {
            YtCustomizeSheetContent(
                settings = settings,
                activeTab = customizeTab,
                onTabChange = { customizeTab = it },
                onUpdate = viewModel::updateSettings,
                audioOnly = audioOnly,
                onToggleAudioOnly = {
                    playerManager.toggleAudioOnly()
                },
                isFullscreen = isFullscreen,
                onToggleFullscreen = { showCustomizeSheet = false; toggleFullscreen() },
                onClose = { showCustomizeSheet = false }
            )
        }
    }

    if (showTranscriptSheet) {
        ModalBottomSheet(onDismissRequest = { showTranscriptSheet = false }, containerColor = YtColors.Surface, dragHandle = null) {
            YtTranscriptSheetContent(
                cues = cues,
                activeCueIdx = activeCueIdx,
                translatedMap = translatedMap,
                targetLang = settings.targetLang,
                showOriginal = settings.ytSubShowOriginal,
                showTranslated = settings.ytSubShowTranslated && settings.ytTranslateMode != "OFF" && settings.ytTranslateMode != "YT_TLANG",
                onSeek = { ms ->
                    playerManager.seekTo(ms)
                    showTranscriptSheet = false
                },
                onSpeak = { txt, isTrans ->
                    viewModel.speak(txt, if (isTrans) settings.targetLang else (selectedTrack?.languageTag?.removeSuffix("-orig") ?: settings.sourceLang))
                },
                onCopy = viewModel::copyText,
                onClose = { showTranscriptSheet = false }
            )
        }
    }

    if (showAiDubSheet) {
        ModalBottomSheet(onDismissRequest = { showAiDubSheet = false }, containerColor = YtColors.Surface, dragHandle = null) {
            YtAiDubSheetContent(
                settings = settings,
                dubState = dubState,
                installedPackIds = installedVoicePacks,
                downloads = voiceDownloads,
                hasCues = cues.isNotEmpty(),
                onUpdateSettings = viewModel::updateSettings,
                onDownloadPack = { spec ->
                    voicePackManager.startDownload(spec) { res ->
                        res.onSuccess {
                            viewModel.updateSettings { it.copy(ytSelectedVoicePackId = spec.id) }
                            viewModel.notify("Installed ${spec.name}")
                        }.onFailure { err ->
                            viewModel.notify(err.message ?: "Download failed")
                        }
                    }
                },
                onCancelDownload = voicePackManager::cancel,
                onDeletePack = { id ->
                    voicePackManager.delete(id)
                    viewModel.notify("Voice pack deleted")
                },
                onTestVoicePack = { spec ->
                    viewModel.notify("Testing ${spec.name}…")
                    dubController.previewVoice(spec, null, "", settings.targetLang, settings.ytSelectedSpeakerId) { res ->
                        res.onSuccess { viewModel.notify(it) }
                            .onFailure { err -> viewModel.notify("Voice error: ${err.message}") }
                    }
                },
                onTestNvidiaVoice = {
                    viewModel.notify("Testing NVIDIA MagpieTTS…")
                    dubController.previewVoice(null, settings.nvidiaApiKey, settings.nvidiaTtsVoice, settings.targetLang, 0) { res ->
                        res.onSuccess { viewModel.notify(it) }
                            .onFailure { err -> viewModel.notify("NVIDIA TTS error: ${err.message}") }
                    }
                },
                onStartBatchDub = {
                    val cur = latestSettings
                    val tgt = cur.targetLang
                    val vKey = currentVideoKey.ifBlank { "default" }
                    val txtFn: (SubtitleCue) -> String = { c ->
                        if (cur.ytTranslateMode == "OFF" || cur.ytTranslateMode == "YT_TLANG") c.text
                        else translatedMap["$tgt|${c.index}"].orEmpty().ifBlank { c.text }
                    }
                    persistCurrentSnapshot()
                    dubController.startBatchDub(vKey, cues, txtFn, tgt, cur)
                },
                onCancelBatchDub = dubController::cancelBatchDub,
                onClearCache = { dubController.clearVideoCache(currentVideoKey.ifBlank { "default" }) },
                onClose = { showAiDubSheet = false }
            )
        }
    }

    if (showLectureCutSheet) {
        ModalBottomSheet(onDismissRequest = { showLectureCutSheet = false }, containerColor = YtColors.Surface, dragHandle = null) {
            YtLectureCutSheetContent(
                settings = settings,
                segments = cutSegments,
                totalDurationMs = durationMs,
                analyzing = analyzingCuts,
                analyzeStatus = analyzeStatus,
                ffmpegState = ffmpegState,
                hasCues = cues.isNotEmpty(),
                hasDubClips = dubState.cachedClips > 0,
                onUpdateSettings = viewModel::updateSettings,
                onRunLocalAnalyze = {
                    val m = media ?: return@YtLectureCutSheetContent
                    analyzingCuts = true
                    analyzeStatus = "Scanning transcript & SponsorBlock…"
                    scope.launch {
                        val local = withContext(Dispatchers.Default) {
                            LectureCutterEngine.analyzeOnDevice(cues, durationMs, latestSettings.ytCutSensitivity)
                        }
                        val sb = if (!isLocalFile && latestSettings.ytUseSponsorBlock) {
                            LectureCutterEngine.fetchSponsorBlockSegments(m.sourceUrl)
                        } else emptyList()
                        val merged = LectureCutterEngine.mergeSegments(local + sb)
                        playerManager.updateCutSegments(merged)
                        analyzeStatus = "Found ${merged.size} BLUE segments (${local.size} on-device, ${sb.size} SponsorBlock)"
                        analyzingCuts = false
                    }
                },
                onRunNvidiaAnalyze = {
                    if (cues.isEmpty()) return@YtLectureCutSheetContent
                    analyzingCuts = true
                    analyzeStatus = "Sending lecture transcript to NVIDIA AI…"
                    scope.launch {
                        NvidiaNimClient.analyzeLectureSegments(
                            apiKey = latestSettings.nvidiaApiKey,
                            model = latestSettings.nvidiaLlmModel,
                            cues = cues,
                            sensitivity = latestSettings.ytCutSensitivity
                        ) { _, msg -> analyzeStatus = msg }
                            .onSuccess { aiSegs ->
                                val sb = if (!isLocalFile && latestSettings.ytUseSponsorBlock && media != null) {
                                    LectureCutterEngine.fetchSponsorBlockSegments(media!!.sourceUrl)
                                } else emptyList()
                                val merged = LectureCutterEngine.mergeSegments(aiSegs + sb)
                                playerManager.updateCutSegments(merged)
                                analyzeStatus = "NVIDIA AI found ${aiSegs.size} cuts (+${sb.size} SponsorBlock)"
                            }
                            .onFailure { err ->
                                analyzeStatus = "NVIDIA AI error: ${err.message}"
                            }
                        analyzingCuts = false
                    }
                },
                onToggleSegmentCut = { segId ->
                    playerManager.updateCutSegments(cutSegments.map { if (it.id == segId) it.copy(isCut = !it.isCut) else it })
                },
                onJumpToSegment = { ms ->
                    playerManager.seekTo(ms)
                    showLectureCutSheet = false
                },
                onClearSegments = {
                    playerManager.updateCutSegments(emptyList())
                    skipMachine.reset()
                    analyzeStatus = ""
                },
                onExportCleanMp4 = {
                    val m = media ?: return@YtLectureCutSheetContent
                    ffmpegEngine.exportCleanLectureMp4(m, isLocalFile, durationMs, cutSegments, m.title)
                },
                onExportDubM4a = {
                    val m = media ?: return@YtLectureCutSheetContent
                    val cur = latestSettings
                    val vKey = currentVideoKey.ifBlank { "default" }
                    val provider = dubController.resolveProvider(cur)
                    val voiceId = if (provider == "NVIDIA") cur.nvidiaTtsVoice else "${cur.ytSelectedVoicePackId}:${cur.ytSelectedSpeakerId}"
                    val tgt = cur.targetLang
                    val timed = cues.mapNotNull { cue ->
                        val txt = if (cur.ytTranslateMode == "OFF" || cur.ytTranslateMode == "YT_TLANG") cue.text
                            else translatedMap["$tgt|${cue.index}"].orEmpty().ifBlank { cue.text }
                        val key = dubController.clipKey(cue.index, txt.trim(), tgt, provider, voiceId)
                        val file = dubController.getCachedClip(key, vKey) ?: return@mapNotNull null
                        cue.startMs to file
                    }
                    ffmpegEngine.exportAiDubbedAudioM4a(m, isLocalFile, durationMs, timed, cur.ytDubOriginalVolume, m.title)
                },
                onExtractWav = {
                    val m = media ?: return@YtLectureCutSheetContent
                    ffmpegEngine.extractWav16k(m, isLocalFile, durationMs, m.title)
                },
                onCancelFfmpeg = ffmpegEngine::cancel,
                onShareFile = ffmpegEngine::shareOutput,
                onClose = { showLectureCutSheet = false }
            )
        }
    }

    if (showTargetPicker) {
        LanguagePickerSheet(
            title = "Translate captions to",
            selectedCode = settings.targetLang,
            favoriteCodes = settings.favoriteLangs,
            includeAuto = false,
            downloadedMlKitCodes = mlKitDownloaded,
            onSelect = { code ->
                viewModel.setTargetLang(code)
                if (settings.ytTranslateMode == "OFF") {
                    viewModel.updateSettings { it.copy(ytTranslateMode = "MLKIT") }
                }
            },
            onDismiss = { showTargetPicker = false }
        )
    }

    if (showExportSheet) {
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }, containerColor = YtColors.Surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Export subtitles", color = YtColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                ExportFormat.entries.forEach { fmt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(YtColors.Pill)
                            .clickable {
                                showExportSheet = false
                                buildSessionSnapshot()?.let { viewModel.exportAndShareSession(it, fmt) }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(".${fmt.extension.uppercase()}", color = YtColors.TextSecondary, fontSize = 11.5.sp, modifier = Modifier.width(52.dp))
                        Text(fmt.label, color = YtColors.TextPrimary, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                        Icon(LucideIcons.ChevronRight, null, tint = YtColors.TextSecondary, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioBigTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) Color(0xFF142436) else YtColors.Surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (active) YtColors.Blue else YtColors.Divider),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier.size(32.dp).background(if (active) YtColors.Blue else YtColors.Pill, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = if (active) Color(0xFF0F0F0F) else YtColors.TextPrimary, modifier = Modifier.size(17.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, color = YtColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = if (active) YtColors.Blue else YtColors.TextSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
