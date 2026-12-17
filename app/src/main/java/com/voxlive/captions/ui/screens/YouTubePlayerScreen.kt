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
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.voxlive.captions.engine.ai.AiDubController
import com.voxlive.captions.engine.ai.BlueSkipStateMachine
import com.voxlive.captions.engine.ai.CutSegment
import com.voxlive.captions.engine.ai.LectureCutterEngine
import com.voxlive.captions.engine.ai.NvidiaNimClient
import com.voxlive.captions.engine.ffmpeg.FFmpegStudioEngine
import com.voxlive.captions.engine.text.ExportFormat
import com.voxlive.captions.engine.youtube.CommentsBatch
import com.voxlive.captions.engine.youtube.ExoPlayerVoskBridge
import com.voxlive.captions.engine.youtube.ExtractedCaptionTrack
import com.voxlive.captions.engine.youtube.ExtractedMedia
import com.voxlive.captions.engine.youtube.NewPipeYouTubeEngine
import com.voxlive.captions.engine.youtube.SubtitleCue
import com.voxlive.captions.engine.youtube.SubtitleParser
import com.voxlive.captions.engine.youtube.YouTubeComment
import com.voxlive.captions.engine.youtube.YouTubeVideoCard
import com.voxlive.captions.ui.components.LanguagePickerSheet
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.LucideIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubePlayerScreen(
    initialUrl: String,
    viewModel: MainViewModel,
    onBack: () -> Unit,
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

    // Feed / Search state
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf(initialUrl) }
    var feedVideos by remember { mutableStateOf<List<YouTubeVideoCard>>(emptyList()) }
    var feedLoading by remember { mutableStateOf(false) }
    var feedTitle by remember { mutableStateOf("Trending") }
    var feedError by remember { mutableStateOf<String?>(null) }

    // Player / Watch state
    var media by remember { mutableStateOf<ExtractedMedia?>(null) }
    var isLocalFile by remember { mutableStateOf(false) }
    var loadingMedia by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var audioOnly by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var lastControlTapMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var retried403 by remember { mutableStateOf(false) }

    // Gesture overlays
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var seekingByUser by remember { mutableStateOf(false) }
    var seekSliderFrac by remember { mutableFloatStateOf(0f) }

    // Subtitles state
    var captionsOff by remember { mutableStateOf(false) }
    var selectedTrack by remember { mutableStateOf<ExtractedCaptionTrack?>(null) }
    var cues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var loadingCues by remember { mutableStateOf(false) }
    val translatedMap = remember { mutableStateMapOf<String, String>() }
    var activeCueIdx by remember { mutableIntStateOf(-1) }
    var liveVoskTranslated by remember { mutableStateOf("") }

    // Comments state
    var commentsBatch by remember { mutableStateOf<CommentsBatch?>(null) }
    var comments by remember { mutableStateOf<List<YouTubeComment>>(emptyList()) }
    var commentsLoading by remember { mutableStateOf(false) }
    var commentsLoadingMore by remember { mutableStateOf(false) }
    var commentsError by remember { mutableStateOf<String?>(null) }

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
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showDescriptionSheet by remember { mutableStateOf(false) }
    var showTranscriptSheet by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showAiDubSheet by remember { mutableStateOf(false) }
    var showLectureCutSheet by remember { mutableStateOf(false) }

    // Studio AI Dubbing + Voice Pack Manager + Lecture Cutter + FFmpeg 8.1 Engine
    val app = remember { context.applicationContext as VoxLiveApp }
    val voicePackManager = app.voicePackManager
    val installedVoicePacks by voicePackManager.installedIds.collectAsState()
    val voiceDownloads by voicePackManager.downloads.collectAsState()
    val dubController = remember {
        AiDubController(context, voicePackManager, app.sherpaTtsEngine, app.ttsSpeaker)
    }
    val dubState by dubController.state.collectAsState()
    val ffmpegEngine = remember { FFmpegStudioEngine(context) }
    val ffmpegState by ffmpegEngine.state.collectAsState()
    val skipMachine = remember { BlueSkipStateMachine() }
    var cutSegments by remember { mutableStateOf<List<CutSegment>>(emptyList()) }
    var analyzingCuts by remember { mutableStateOf(false) }
    var analyzeStatus by remember { mutableStateOf("") }
    var skippedBanner by remember { mutableStateOf<CutSegment?>(null) }

    // Clear "Skipped: ..." toast banner after 3.8s
    LaunchedEffect(skippedBanner) {
        if (skippedBanner != null) {
            delay(3800L)
            skippedBanner = null
        }
    }

    // ExoPlayer + TeeAudioProcessor -> Vosk PCM live bridge (zero MediaProjection / zero mic!)
    val voskBridge = remember { ExoPlayerVoskBridge() }
    val voskState by voskBridge.state.collectAsState()
    val exoPlayer = remember {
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
            playWhenReady = true
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setAudioOffloadPreferences(
                    TrackSelectionParameters.AudioOffloadPreferences.Builder()
                        .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED)
                        .build()
                )
                .build()
        }
    }

    fun showControls() {
        controlsVisible = true
        lastControlTapMs = System.currentTimeMillis()
    }

    fun loadTrack(track: ExtractedCaptionTrack, useTlangTarget: String? = null) {
        selectedTrack = track
        captionsOff = false
        loadingCues = true
        activeCueIdx = -1
        if (latestSettings.ytVoskFallbackEnabled) {
            voskBridge.stop()
            viewModel.updateSettings { it.copy(ytVoskFallbackEnabled = false) }
        }
        scope.launch {
            NewPipeYouTubeEngine.fetchCues(track, tlangCode = useTlangTarget)
                .onSuccess { list ->
                    cues = list
                    translatedMap.clear()
                }
                .onFailure { err ->
                    cues = emptyList()
                    viewModel.notify(err.message ?: "Caption track failed")
                }
            loadingCues = false
        }
    }

    fun loadComments(videoUrl: String) {
        commentsBatch = null
        comments = emptyList()
        commentsError = null
        commentsLoading = true
        scope.launch {
            NewPipeYouTubeEngine.fetchComments(videoUrl)
                .onSuccess { batch ->
                    commentsBatch = batch
                    comments = batch.items
                }
                .onFailure { err ->
                    commentsError = err.message ?: "Could not load comments"
                }
            commentsLoading = false
        }
    }

    fun loadMoreComments() {
        val batch = commentsBatch ?: return
        val info = batch.info ?: return
        val next = batch.nextPage ?: return
        if (commentsLoadingMore) return
        commentsLoadingMore = true
        scope.launch {
            NewPipeYouTubeEngine.fetchMoreComments(info, next)
                .onSuccess { more ->
                    commentsBatch = more
                    comments = (comments + more.items).distinctBy { it.id }
                }
                .onFailure { err -> viewModel.notify(err.message ?: "Failed to load more") }
            commentsLoadingMore = false
        }
    }

    fun openVideo(rawUrl: String, isRetry: Boolean = false) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        isLocalFile = false
        loadingMedia = true
        errorMsg = null
        searchOpen = false
        if (!isRetry) retried403 = false
        scope.launch {
            NewPipeYouTubeEngine.extract(trimmed)
                .onSuccess { extracted ->
                    media = extracted
                    val playUrl = if (audioOnly) extracted.audioStreamUrl ?: extracted.hlsUrl ?: extracted.videoStreamUrl
                    else extracted.bestPlayableUrl
                    if (playUrl != null) {
                        val pos = if (isRetry) exoPlayer.currentPosition else 0L
                        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(playUrl)))
                        exoPlayer.prepare()
                        if (pos > 0L) exoPlayer.seekTo(pos)
                        exoPlayer.playbackParameters = PlaybackParameters(latestSettings.ytPlaybackSpeed.coerceIn(0.25f, 3.0f))
                        exoPlayer.repeatMode = if (latestSettings.ytRepeatVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                        exoPlayer.playWhenReady = true
                        showControls()
                    } else {
                        errorMsg = "No playable stream URL returned."
                    }

                    if (!isRetry) {
                        cutSegments = emptyList()
                        analyzeStatus = ""
                        skipMachine.reset()
                        dubController.resetCueCursor()
                        loadComments(extracted.sourceUrl)
                        if (latestSettings.ytUseSponsorBlock) {
                            scope.launch {
                                val sb = LectureCutterEngine.fetchSponsorBlockSegments(extracted.sourceUrl)
                                if (sb.isNotEmpty()) {
                                    cutSegments = LectureCutterEngine.mergeSegments(cutSegments + sb)
                                }
                            }
                        }
                        val pref = NewPipeYouTubeEngine.pickPreferredTrack(extracted.captionTracks, latestSettings.sourceLang)
                        if (pref != null) {
                            val tlang = if (latestSettings.ytTranslateMode == "YT_TLANG") latestSettings.targetLang else null
                            loadTrack(pref, useTlangTarget = tlang)
                        } else {
                            selectedTrack = null
                            cues = emptyList()
                            captionsOff = true
                        }
                    }
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "Could not load video."
                }
            loadingMedia = false
        }
    }

    fun runSearchOrOpen(input: String) {
        val q = input.trim()
        if (q.isEmpty()) return
        if (SubtitleParser.extractUrl(q) != null) {
            openVideo(q)
            return
        }
        // Return to feed view & search YouTube
        media = null
        feedLoading = true
        feedError = null
        feedTitle = "Results for \"$q\""
        scope.launch {
            NewPipeYouTubeEngine.search(q)
                .onSuccess { items -> feedVideos = items }
                .onFailure { err -> feedError = err.message ?: "Search failed" }
            feedLoading = false
        }
    }

    fun loadTrending() {
        feedLoading = true
        feedError = null
        feedTitle = "Trending"
        scope.launch {
            NewPipeYouTubeEngine.fetchTrending()
                .onSuccess { items -> feedVideos = items }
                .onFailure { err -> feedError = err.message ?: "Paste a URL or search above" }
            feedLoading = false
        }
    }

    // Local video/audio file picker (works 100% offline with zero MediaProjection!)
    val localMediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: "Local media"
            isLocalFile = true
            cues = emptyList()
            selectedTrack = null
            translatedMap.clear()
            comments = emptyList()
            commentsBatch = null
            media = ExtractedMedia(
                sourceUrl = uri.toString(),
                title = name,
                uploaderName = "Local file",
                uploaderAvatarUrl = null,
                subscriberCount = -1L,
                thumbnailUrl = null,
                descriptionText = "Playing local file from device storage. Open CC to load an .SRT/.VTT file or enable Live offline captions (Vosk).",
                viewCount = -1L,
                likeCount = -1L,
                publishedText = "",
                durationSec = 0L,
                videoStreamUrl = uri.toString(),
                audioStreamUrl = null,
                hlsUrl = null,
                isLive = false,
                captionTracks = emptyList(),
                chapters = emptyList(),
                relatedVideos = emptyList()
            )
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            showControls()
        }
    }

    // External .SRT / .VTT / .TTML subtitle file picker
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
                        cues = list
                        captionsOff = false
                        selectedTrack = ExtractedCaptionTrack("local", "und", "External file", false, true, false, uri.toString(), "LOCAL")
                        translatedMap.clear()
                        viewModel.notify("Loaded ${list.size} subtitle lines")
                    }
                }.onFailure { viewModel.notify("Failed to read subtitle file") }
            }
        }
    }

    // Initial load: open shared URL OR load YouTube trending feed
    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank()) openVideo(initialUrl)
        else if (feedVideos.isEmpty() && media == null) loadTrending()
    }

    // Sync speed & loop settings
    LaunchedEffect(settings.ytPlaybackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(settings.ytPlaybackSpeed.coerceIn(0.25f, 3.0f))
    }
    LaunchedEffect(settings.ytRepeatVideo) {
        exoPlayer.repeatMode = if (settings.ytRepeatVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    // Manage ExoPlayer -> Vosk live bridge lifecycle
    LaunchedEffect(settings.ytVoskFallbackEnabled, settings.sourceLang, media != null) {
        if (settings.ytVoskFallbackEnabled && media != null) {
            val dir = viewModel.getBestVoskModelDir(settings.sourceLang)
            if (dir != null) {
                val ok = withContext(Dispatchers.IO) { voskBridge.start(dir) }
                if (!ok) viewModel.updateSettings { it.copy(ytVoskFallbackEnabled = false) }
            } else {
                viewModel.notify("Download a Vosk model in Models tab first")
                viewModel.updateSettings { it.copy(ytVoskFallbackEnabled = false) }
            }
        } else {
            voskBridge.stop()
        }
    }

    // Translate live Vosk text when enabled
    LaunchedEffect(voskState.finalText, voskState.partialText, settings.ytTranslateMode, settings.targetLang) {
        if (!settings.ytVoskFallbackEnabled || settings.ytTranslateMode == "OFF") {
            liveVoskTranslated = ""
            return@LaunchedEffect
        }
        val text = voskState.finalText.ifBlank { voskState.partialText }
        if (text.length < 4) return@LaunchedEffect
        if (voskState.partialText.isNotBlank() && voskState.finalText.isBlank()) delay(550L)
        liveVoskTranslated = viewModel.translateDirectText(text, settings.sourceLang, settings.targetLang)
    }

    // ExoPlayer listener
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) durationMs = exoPlayer.duration.coerceAtLeast(0L)
            }
            override fun onPlayerError(error: PlaybackException) {
                val m = media
                if (!retried403 && !isLocalFile && m != null) {
                    retried403 = true
                    viewModel.notify("Refreshing stream…")
                    openVideo(m.sourceUrl, isRetry = true)
                } else {
                    errorMsg = "Playback error: ${error.localizedMessage ?: "Try audio only or refresh."}"
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            voskBridge.stop()
            dubController.release()
            ffmpegEngine.cancel()
            if (isFullscreen) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Auto-hide controls after 3.5s during playback
    LaunchedEffect(controlsVisible, isPlaying, lastControlTapMs) {
        if (controlsVisible && isPlaying) {
            delay(3500L)
            controlsVisible = false
        }
    }

    // Clear gesture HUD after 1s
    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(950L)
            gestureHudText = null
        }
    }

    // Poll player position, active cue, BLUE-segment smart skip rule & AI Voice Dubbing at 100ms
    LaunchedEffect(cues, exoPlayer, cutSegments) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)

            // Exact BLUE segment rule: auto-skip on normal entry, never skip if user landed inside!
            val skipTarget = skipMachine.checkSkip(positionMs, cutSegments, latestSettings.ytCutEnabled)
            if (skipTarget != null && exoPlayer.isPlaying) {
                exoPlayer.seekTo(skipTarget.endMs)
                dubController.resetCueCursor()
                skippedBanner = skipTarget
                positionMs = skipTarget.endMs
            }

            if (cues.isNotEmpty()) {
                val syncedPos = (positionMs + latestSettings.ytSubSyncOffsetMs).coerceAtLeast(0L)
                activeCueIdx = SubtitleParser.findActiveCueIndex(cues, syncedPos)
                val cue = cues.getOrNull(activeCueIdx)
                val curSettings = latestSettings
                val tgtLang = curSettings.targetLang
                val textForDub: (SubtitleCue) -> String = { c ->
                    if (curSettings.ytTranslateMode == "OFF" || curSettings.ytTranslateMode == "YT_TLANG") c.text
                    else translatedMap["$tgtLang|${c.index}"].orEmpty().ifBlank { c.text }
                }
                if (curSettings.ytDubEnabled && activeCueIdx >= 0) {
                    dubController.prefetchLookAhead(cues, activeCueIdx, textForDub, tgtLang, curSettings)
                    dubController.onCueTick(
                        cue = cue,
                        spokenText = cue?.let(textForDub).orEmpty(),
                        targetLang = tgtLang,
                        settings = curSettings,
                        isVideoPlaying = exoPlayer.isPlaying,
                        videoSpeed = curSettings.ytPlaybackSpeed
                    ) { duck ->
                        exoPlayer.volume = if (duck) curSettings.ytDubOriginalVolume.coerceIn(0f, 1f) else 1f
                    }
                } else {
                    if (exoPlayer.volume < 0.99f) exoPlayer.volume = 1f
                    dubController.onCueTick(null, "", tgtLang, curSettings, false, 1f) {
                        exoPlayer.volume = 1f
                    }
                }
            } else {
                activeCueIdx = -1
                if (exoPlayer.volume < 0.99f) exoPlayer.volume = 1f
            }
            delay(100L)
        }
    }

    // Reload track when switching to/from YouTube tlang mode
    LaunchedEffect(settings.ytTranslateMode, settings.targetLang) {
        translatedMap.clear()
        val track = selectedTrack
        if (!captionsOff && track != null && track.id != "local" && settings.ytTranslateMode == "YT_TLANG") {
            loadTrack(track, useTlangTarget = settings.targetLang)
        }
    }

    // Look-ahead pre-translator for on-device ML Kit / Hybrid modes (active + next 8 cues)
    LaunchedEffect(activeCueIdx, cues, settings.targetLang, settings.ytTranslateMode) {
        val mode = settings.ytTranslateMode
        if (cues.isEmpty() || captionsOff || mode == "OFF" || mode == "YT_TLANG") return@LaunchedEffect
        val start = activeCueIdx.coerceAtLeast(0)
        val end = (start + 9).coerceAtMost(cues.size)
        val srcLang = selectedTrack?.languageTag?.removeSuffix("-orig") ?: settings.sourceLang
        val tgtLang = settings.targetLang
        for (i in start until end) {
            val key = "$tgtLang|$i"
            if (translatedMap.containsKey(key)) continue
            val txt = cues[i].text
            if (txt.isBlank()) continue
            val tr = viewModel.translateDirectText(txt, srcLang, tgtLang)
            if (tr.isNotBlank()) translatedMap[key] = tr
        }
    }

    fun toggleFullscreen() {
        val next = !isFullscreen
        isFullscreen = next
        activity?.requestedOrientation = if (next) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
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

    // Current subtitle lines (either caption track OR live Vosk PCM bridge)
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else YtColors.Bg)
    ) {
        // ===== PURE YOUTUBE TOP BAR (hidden during watch fullscreen) =====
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
                if (searchOpen) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .background(YtColors.Pill, RoundedCornerShape(18.dp))
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = YtColors.TextPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(YtColors.Red),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { runSearchOrOpen(searchQuery) }),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                if (searchQuery.isEmpty()) Text("Search YouTube or paste URL", color = YtColors.TextSecondary, fontSize = 13.5.sp)
                                inner()
                            }
                        )
                        if (searchQuery.isNotEmpty()) {
                            Icon(LucideIcons.X, null, tint = YtColors.TextSecondary, modifier = Modifier.size(16.dp).clickable { searchQuery = "" })
                        } else {
                            Icon(LucideIcons.ClipboardPaste, null, tint = YtColors.TextSecondary, modifier = Modifier.size(16.dp).clickable {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cb.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                val url = SubtitleParser.extractUrl(clip) ?: clip
                                if (url.isNotBlank()) {
                                    searchQuery = url
                                    runSearchOrOpen(url)
                                }
                            })
                        }
                    }
                    IconButton(onClick = { runSearchOrOpen(searchQuery) }, modifier = Modifier.size(38.dp)) {
                        Icon(LucideIcons.Search, "Go", tint = YtColors.TextPrimary, modifier = Modifier.size(19.dp))
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(width = 28.dp, height = 20.dp)
                            .background(YtColors.Red, RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(LucideIcons.Play, null, tint = Color.White, modifier = Modifier.size(12.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("YouTube", color = YtColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { localMediaLauncher.launch(arrayOf("video/*", "audio/*")) }, modifier = Modifier.size(38.dp)) {
                        Icon(LucideIcons.FolderOpen, "Open local file", tint = YtColors.TextPrimary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = { searchOpen = true }, modifier = Modifier.size(38.dp)) {
                        Icon(LucideIcons.Search, "Search", tint = YtColors.TextPrimary, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        // ===== WATCH MODE: CUSTOM GLITCH-FREE 16:9 PLAYER =====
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
                            useController = false // Custom Compose YouTube controls eliminate all overlap glitches!
                            resizeMode = resizeInt
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { pv -> pv.resizeMode = resizeInt },
                    modifier = Modifier.fillMaxSize()
                )

                // Tap & swipe gesture layer (Next Player-style brightness/volume/seek)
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
                                    val target = (exoPlayer.currentPosition + delta).coerceIn(0L, durationMs.coerceAtLeast(0L))
                                    skipMachine.onUserSeekedTo(target, cutSegments)
                                    dubController.resetCueCursor()
                                    exoPlayer.seekTo(target)
                                    gestureHudText = if (delta < 0) "-10s" else "+10s"
                                }
                            )
                        }
                        .pointerInput(frameW, frameH) {
                            var startX = 0f
                            var startY = 0f
                            var mode = 0 // 0=none, 1=bright, 2=vol, 3=seek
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
                                                skipMachine.onUserSeekedTo(target, cutSegments)
                                                dubController.resetCueCursor()
                                                exoPlayer.seekTo(target)
                                                gestureHudText = "${NewPipeYouTubeEngine.formatDuration(target / 1000L)} (${if (seekDelta >= 0) "+" else ""}${seekDelta / 1000L}s)"
                                            }
                                        }
                                    }
                                }
                            )
                        }
                )

                // Custom YouTube Overlay Controls (clean scrim, zero overlap!)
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
                                    listOf(Color.Black.copy(0.68f), Color.Black.copy(0.18f), Color.Black.copy(0.75f))
                                )
                            )
                    ) {
                        // Top bar inside player
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (isFullscreen) toggleFullscreen() else { media = null; voskBridge.stop(); exoPlayer.stop() } },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(LucideIcons.ChevronDown, "Minimize", tint = Color.White, modifier = Modifier.size(21.dp))
                            }
                            if (isFullscreen) {
                                Text(
                                    media!!.title,
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                            // CC button (with red YouTube underline when active!)
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showCcSheet = true; showControls() }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(LucideIcons.Captions, "Captions & Translate", tint = Color.White, modifier = Modifier.size(20.dp))
                                if (!captionsOff || settings.ytVoskFallbackEnabled) {
                                    Box(Modifier.width(18.dp).height(2.dp).background(YtColors.Red, RoundedCornerShape(1.dp)))
                                }
                            }
                            IconButton(onClick = { showCustomizeSheet = true; showControls() }, modifier = Modifier.size(34.dp)) {
                                Icon(LucideIcons.Settings, "Player settings", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }

                        // Center transport controls
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(26.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(0.4f)).clickable {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)); showControls()
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(LucideIcons.RotateCcw, "-10s", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            Box(
                                modifier = Modifier.size(54.dp).clip(CircleShape).background(Color.Black.copy(0.5f)).clickable {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    showControls()
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isBuffering) {
                                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp, color = Color.White)
                                } else {
                                    Icon(
                                        if (isPlaying) LucideIcons.Pause else LucideIcons.Play,
                                        "Play/Pause",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(0.4f)).clickable {
                                    exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))); showControls()
                                },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(LucideIcons.RotateCw, "+10s", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }

                        // Bottom YouTube timecode + thin red seekbar + fullscreen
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
                                // BLUE non-lecture segments overlay right on the seekbar!
                                if (settings.ytShowBlueSegments && durationMs > 0L && cutSegments.any { it.isCut }) {
                                    Canvas(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(4.dp)) {
                                        val w = size.width
                                        val h = size.height
                                        cutSegments.filter { it.isCut }.forEach { seg ->
                                            val sx = (seg.startMs.toFloat() / durationMs).coerceIn(0f, 1f) * w
                                            val ex = (seg.endMs.toFloat() / durationMs).coerceIn(0f, 1f) * w
                                            drawRect(
                                                color = YtColors.Blue,
                                                topLeft = Offset(sx, 0f),
                                                size = Size((ex - sx).coerceAtLeast(3f), h)
                                            )
                                        }
                                    }
                                }
                                Slider(
                                    value = if (seekingByUser) seekSliderFrac else if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                                    onValueChange = { f -> seekingByUser = true; seekSliderFrac = f; showControls() },
                                    onValueChangeFinished = {
                                        if (durationMs > 0L) {
                                            val target = (seekSliderFrac * durationMs).toLong()
                                            skipMachine.onUserSeekedTo(target, cutSegments)
                                            dubController.resetCueCursor()
                                            exoPlayer.seekTo(target)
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

                // Thin red progress bar (+ BLUE non-lecture markers!) at bottom edge when controls are hidden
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
                                    drawRect(
                                        color = YtColors.Blue,
                                        topLeft = Offset(sx, 0f),
                                        size = Size((ex - sx).coerceAtLeast(3f), h)
                                    )
                                }
                            }
                        }
                    }
                }

                // Transient "Skipped non-lecture part · Tap to watch" pill (lets user jump INTO blue & finish it!)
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
                                skipMachine.onUserSeekedTo(backMs, cutSegments)
                                dubController.resetCueCursor()
                                exoPlayer.seekTo(backMs)
                                skippedBanner = null
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(LucideIcons.FastForward, null, tint = YtColors.Blue, modifier = Modifier.size(14.dp))
                            Text(
                                "Skipped: ${seg.label} · Tap to watch",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Gesture HUD badge (brightness / volume / seek)
                gestureHudText?.let { txt ->
                    Surface(
                        color = Color.Black.copy(0.75f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Text(txt, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }

                // Freely draggable bilingual subtitle overlay (auto-lifted above controls bar!)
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

        // ===== BELOW PLAYER: PURE YOUTUBE WATCH FEED OR HOME/SEARCH FEED =====
        if (!isFullscreen) {
            if (media != null) {
                val m = media!!
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().background(YtColors.Bg),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    // Error banner if any
                    errorMsg?.let { err ->
                        item {
                            Surface(
                                color = Color(0xFF2B1517),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(12.dp)
                            ) {
                                Text(err, color = Color(0xFFFF8A8A), fontSize = 12.5.sp, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }

                    // Video Title & Meta (tap opens Description sheet)
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDescriptionSheet = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(m.title, color = YtColors.TextPrimary, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                            val meta = buildList {
                                if (m.viewCount >= 0L) add("${NewPipeYouTubeEngine.formatCount(m.viewCount)} views")
                                if (m.publishedText.isNotBlank()) add(m.publishedText)
                                add("...more")
                            }.joinToString("  ")
                            Text(meta, color = YtColors.TextSecondary, fontSize = 12.sp)
                        }
                    }

                    // Channel Row
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AvatarCircle(url = m.uploaderAvatarUrl, fallbackName = m.uploaderName, sizeDp = 36)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.uploaderName.ifBlank { "Channel" }, color = YtColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (m.subscriberCount >= 0L) {
                                    Text("${NewPipeYouTubeEngine.formatCount(m.subscriberCount)} subscribers", color = YtColors.TextSecondary, fontSize = 11.5.sp)
                                }
                            }
                            YtActionPill(
                                label = if (audioOnly) "Audio" else "Video",
                                icon = if (audioOnly) LucideIcons.Headphones else LucideIcons.Tv,
                                active = audioOnly
                            ) {
                                val next = !audioOnly
                                audioOnly = next
                                val u = if (next) m.audioStreamUrl ?: m.hlsUrl ?: m.videoStreamUrl else m.bestPlayableUrl
                                u?.let {
                                    val pos = exoPlayer.currentPosition
                                    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(it)))
                                    exoPlayer.prepare()
                                    exoPlayer.seekTo(pos)
                                    exoPlayer.playWhenReady = true
                                }
                            }
                        }
                    }

                    // Horizontal YouTube Action Pill Row
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (m.likeCount >= 0L) {
                                YtActionPill(NewPipeYouTubeEngine.formatCount(m.likeCount), LucideIcons.ThumbsUp) {}
                            }
                            YtActionPill("Captions & Translate", LucideIcons.Captions, active = !captionsOff || settings.ytVoskFallbackEnabled) {
                                showCcSheet = true
                            }
                            YtActionPill(
                                label = if (settings.ytDubEnabled) "AI Dub ON" else "AI Dub",
                                icon = LucideIcons.Sparkles,
                                active = settings.ytDubEnabled
                            ) {
                                showAiDubSheet = true
                            }
                            val cutCount = cutSegments.count { it.isCut }
                            YtActionPill(
                                label = if (cutCount > 0) "Lecture Cut ($cutCount)" else "Lecture Cut",
                                icon = LucideIcons.Scissors,
                                active = settings.ytCutEnabled && cutCount > 0
                            ) {
                                showLectureCutSheet = true
                            }
                            YtActionPill("Transcript", LucideIcons.ListVideo) {
                                showTranscriptSheet = true
                            }
                            YtActionPill("${String.format(Locale.US, "%.2f", settings.ytPlaybackSpeed).trimEnd('0').trimEnd('.')}x", LucideIcons.Gauge) {
                                customizeTab = 2; showCustomizeSheet = true
                            }
                            YtActionPill("Save", LucideIcons.Save) {
                                buildSessionSnapshot()?.let(viewModel::saveSession)
                                    ?: viewModel.notify("No caption lines to save yet")
                            }
                            YtActionPill("Export", LucideIcons.Download) {
                                if (cues.isEmpty()) viewModel.notify("No captions to export")
                                else showExportSheet = true
                            }
                            YtActionPill("Share", LucideIcons.Share2) {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, m.sourceUrl)
                                }
                                context.startActivity(Intent.createChooser(share, "Share video"))
                            }
                            YtActionPill("Loop", LucideIcons.Repeat, active = settings.ytRepeatVideo) {
                                viewModel.updateSettings { it.copy(ytRepeatVideo = !it.ytRepeatVideo) }
                            }
                            YtActionPill("Local file", LucideIcons.FolderOpen) {
                                localMediaLauncher.launch(arrayOf("video/*", "audio/*"))
                            }
                        }
                    }

                    // Chapters strip (when video has chapters)
                    if (m.chapters.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                m.chapters.forEach { ch ->
                                    Surface(
                                        color = YtColors.Pill,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                            skipMachine.onUserSeekedTo(ch.startMs, cutSegments)
                                            dubController.resetCueCursor()
                                            exoPlayer.seekTo(ch.startMs)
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

                    // YouTube Comments Preview Card (tap opens full paginated Comments Sheet!)
                    if (!isLocalFile) {
                        item {
                            Surface(
                                color = YtColors.Pill,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showCommentsSheet = true }
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Comments", color = YtColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                        val cnt = commentsBatch?.totalCount ?: -1
                                        if (cnt > 0) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(NewPipeYouTubeEngine.formatCount(cnt.toLong()), color = YtColors.TextSecondary, fontSize = 12.5.sp)
                                        }
                                    }
                                    val first = comments.firstOrNull()
                                    when {
                                        commentsLoading -> Text("Loading comments…", color = YtColors.TextSecondary, fontSize = 12.sp)
                                        commentsBatch?.disabled == true -> Text("Comments are turned off.", color = YtColors.TextSecondary, fontSize = 12.sp)
                                        first != null -> Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AvatarCircle(url = first.avatarUrl, fallbackName = first.author, sizeDp = 24)
                                            Text(first.text, color = YtColors.TextPrimary, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                        else -> Text(commentsError ?: "Tap to view comments", color = YtColors.TextSecondary, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Related / Up Next feed
                    if (m.relatedVideos.isNotEmpty()) {
                        itemsIndexed(m.relatedVideos, key = { idx, it -> "${idx}_${it.url}" }) { _, rel ->
                            YtFeedVideoCard(rel, onClick = { openVideo(rel.url) })
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            } else {
                // Home / Search Feed
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // Chip strip (Trending / Paste link / Local file / Mic overlay fallback)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        YtActionPill("Trending", LucideIcons.Flame, active = feedTitle == "Trending") { loadTrending() }
                        YtActionPill("Paste link", LucideIcons.Link) {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cb.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            val url = SubtitleParser.extractUrl(clip)
                            if (url != null) openVideo(url)
                            else { searchOpen = true; viewModel.notify("Copy a video link first or search") }
                        }
                        YtActionPill("Local file", LucideIcons.FolderOpen) {
                            localMediaLauncher.launch(arrayOf("video/*", "audio/*"))
                        }
                        YtActionPill("Mic overlay", LucideIcons.Mic) {
                            onSwitchToOverlayFallback(AudioSourceMode.MICROPHONE)
                        }
                    }
                    when {
                        feedLoading || loadingMedia -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp, color = YtColors.TextPrimary)
                                Text(if (loadingMedia) "Opening video…" else "Loading feed…", color = YtColors.TextSecondary, fontSize = 13.sp)
                            }
                        }
                        feedVideos.isEmpty() -> Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(feedError ?: "Search YouTube or paste a video link.", color = YtColors.TextSecondary, textAlign = TextAlign.Center, fontSize = 13.5.sp)
                                YtActionPill("Search / paste URL", LucideIcons.Search) { searchOpen = true }
                            }
                        }
                        else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                            itemsIndexed(feedVideos, key = { idx, it -> "${idx}_${it.url}" }) { _, vid ->
                                YtFeedVideoCard(vid, onClick = { openVideo(vid.url) })
                                Spacer(Modifier.height(6.dp))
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
                    captionsOff = true
                    voskBridge.stop()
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
                    if (next) captionsOff = true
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
                    val m = media ?: return@YtCustomizeSheetContent
                    val next = !audioOnly
                    audioOnly = next
                    val u = if (next) m.audioStreamUrl ?: m.hlsUrl ?: m.videoStreamUrl else m.bestPlayableUrl
                    u?.let {
                        val pos = exoPlayer.currentPosition
                        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(it)))
                        exoPlayer.prepare(); exoPlayer.seekTo(pos); exoPlayer.playWhenReady = true
                    }
                },
                isFullscreen = isFullscreen,
                onToggleFullscreen = { showCustomizeSheet = false; toggleFullscreen() },
                onClose = { showCustomizeSheet = false }
            )
        }
    }

    if (showCommentsSheet) {
        ModalBottomSheet(onDismissRequest = { showCommentsSheet = false }, containerColor = YtColors.Surface, dragHandle = null) {
            YtCommentsSheetContent(
                comments = comments,
                totalCount = commentsBatch?.totalCount ?: 0,
                loading = commentsLoading,
                loadingMore = commentsLoadingMore,
                disabled = commentsBatch?.disabled == true,
                hasMore = commentsBatch?.nextPage != null,
                error = commentsError,
                onLoadMore = ::loadMoreComments,
                onClose = { showCommentsSheet = false }
            )
        }
    }

    if (showDescriptionSheet && media != null) {
        ModalBottomSheet(onDismissRequest = { showDescriptionSheet = false }, containerColor = YtColors.Surface, dragHandle = null) {
            YtDescriptionSheetContent(
                media = media!!,
                onSeekChapter = { ms ->
                    skipMachine.onUserSeekedTo(ms, cutSegments)
                    dubController.resetCueCursor()
                    exoPlayer.seekTo(ms)
                    showDescriptionSheet = false
                },
                onClose = { showDescriptionSheet = false }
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
                    skipMachine.onUserSeekedTo(ms, cutSegments)
                    dubController.resetCueCursor()
                    exoPlayer.seekTo(ms)
                    exoPlayer.playWhenReady = true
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
                    scope.launch {
                        voicePackManager.downloadAndInstall(spec)
                            .onSuccess {
                                viewModel.updateSettings { it.copy(ytSelectedVoicePackId = spec.id) }
                                viewModel.notify("Installed ${spec.name}")
                            }
                            .onFailure { err -> viewModel.notify(err.message ?: "Download failed") }
                    }
                },
                onCancelDownload = voicePackManager::cancel,
                onDeletePack = { id ->
                    voicePackManager.delete(id)
                    viewModel.notify("Voice pack deleted")
                },
                onStartBatchDub = {
                    val cur = latestSettings
                    val tgt = cur.targetLang
                    val txtFn: (SubtitleCue) -> String = { c ->
                        if (cur.ytTranslateMode == "OFF" || cur.ytTranslateMode == "YT_TLANG") c.text
                        else translatedMap["$tgt|${c.index}"].orEmpty().ifBlank { c.text }
                    }
                    dubController.startBatchDub(cues, txtFn, tgt, cur)
                },
                onCancelBatchDub = dubController::cancelBatchDub,
                onClearCache = dubController::clearCache,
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
                        cutSegments = merged
                        analyzeStatus = "Found ${merged.size} non-lecture BLUE segments (${local.size} on-device, ${sb.size} SponsorBlock)"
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
                                cutSegments = merged
                                analyzeStatus = "NVIDIA AI found ${aiSegs.size} non-lecture parts (+${sb.size} SponsorBlock)"
                            }
                            .onFailure { err ->
                                analyzeStatus = "NVIDIA AI error: ${err.message}"
                            }
                        analyzingCuts = false
                    }
                },
                onToggleSegmentCut = { segId ->
                    cutSegments = cutSegments.map { if (it.id == segId) it.copy(isCut = !it.isCut) else it }
                },
                onJumpToSegment = { ms ->
                    skipMachine.onUserSeekedTo(ms, cutSegments)
                    dubController.resetCueCursor()
                    exoPlayer.seekTo(ms)
                    exoPlayer.playWhenReady = true
                    showLectureCutSheet = false
                },
                onClearSegments = {
                    cutSegments = emptyList()
                    skipMachine.reset()
                    analyzeStatus = ""
                },
                onExportCleanMp4 = {
                    val m = media ?: return@YtLectureCutSheetContent
                    scope.launch {
                        val src = resolveMediaInputForFfmpeg(context, m, isLocalFile)
                        if (src != null) {
                            ffmpegEngine.exportCleanLectureMp4(src, durationMs, cutSegments, m.title)
                        } else {
                            viewModel.notify("No playable video source available for FFmpeg")
                        }
                    }
                },
                onExportDubM4a = {
                    val m = media ?: return@YtLectureCutSheetContent
                    scope.launch {
                        val src = resolveMediaInputForFfmpeg(context, m, isLocalFile, preferAudio = true)
                        if (src != null) {
                            val cur = latestSettings
                            val provider = dubController.resolveProvider(cur)
                            val voiceId = if (provider == "NVIDIA") cur.nvidiaTtsVoice else "${cur.ytSelectedVoicePackId}:${cur.ytSelectedSpeakerId}"
                            val tgt = cur.targetLang
                            val timed = cues.mapNotNull { cue ->
                                val txt = if (cur.ytTranslateMode == "OFF" || cur.ytTranslateMode == "YT_TLANG") cue.text
                                    else translatedMap["$tgt|${cue.index}"].orEmpty().ifBlank { cue.text }
                                val key = dubController.clipKey(cue.index, txt.trim(), tgt, provider, voiceId)
                                val file = dubController.getCachedClip(key) ?: return@mapNotNull null
                                cue.startMs to file
                            }
                            ffmpegEngine.exportAiDubbedAudioM4a(src, durationMs, timed, cur.ytDubOriginalVolume, m.title)
                        } else {
                            viewModel.notify("No audio source available for FFmpeg")
                        }
                    }
                },
                onExtractWav = {
                    val m = media ?: return@YtLectureCutSheetContent
                    scope.launch {
                        val src = resolveMediaInputForFfmpeg(context, m, isLocalFile, preferAudio = true)
                        if (src != null) {
                            ffmpegEngine.extractWav16k(src, durationMs, m.title)
                        } else {
                            viewModel.notify("No source available for FFmpeg")
                        }
                    }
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

/**
 * Resolves a real filesystem path for local `content://` URIs (copying into cacheDir safely on IO)
 * or returns the direct HTTPS media stream URL for FFmpeg 8.1 LTS processing.
 */
private suspend fun resolveMediaInputForFfmpeg(
    context: Context,
    media: ExtractedMedia,
    isLocalFile: Boolean,
    preferAudio: Boolean = false
): String? = withContext(Dispatchers.IO) {
    if (!isLocalFile) {
        return@withContext if (preferAudio) {
            media.audioStreamUrl ?: media.hlsUrl ?: media.bestPlayableUrl
        } else {
            media.bestPlayableUrl
        }
    }
    val uri = runCatching { Uri.parse(media.sourceUrl) }.getOrNull() ?: return@withContext null
    runCatching {
        val out = java.io.File(context.cacheDir, "ffmpeg_input_media.bin")
        context.contentResolver.openInputStream(uri)?.use { input ->
            out.outputStream().use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
        } ?: return@withContext null
        out.absolutePath
    }.getOrNull()
}
