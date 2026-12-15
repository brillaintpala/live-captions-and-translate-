package com.voxlive.captions.ui.screens

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.CaptionSegment
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.data.model.TranscriptSession
import com.voxlive.captions.engine.text.ExportFormat
import com.voxlive.captions.engine.text.TranscriptExporter
import com.voxlive.captions.engine.youtube.ExtractedCaptionTrack
import com.voxlive.captions.engine.youtube.ExtractedMedia
import com.voxlive.captions.engine.youtube.NewPipeYouTubeEngine
import com.voxlive.captions.engine.youtube.SubtitleCue
import com.voxlive.captions.engine.youtube.SubtitleParser
import com.voxlive.captions.ui.components.LanguagePickerSheet
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.LucideIcons
import com.voxlive.captions.ui.theme.VoxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val SUBTITLE_SWATCHES = listOf(
    "#FFFFFF" to "White",
    "#FDE68A" to "Warm",
    "#D4D4D8" to "Zinc",
    "#86EFAC" to "Mint",
    "#7DD3FC" to "Sky",
    "#FDA4AF" to "Rose"
)

private fun parseColorSafe(hex: String, fallback: Color = Color.White): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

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
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val settings by viewModel.settings.collectAsState()
    val latestSettings by rememberUpdatedState(settings)
    val mlKitDownloaded by viewModel.mlKitDownloaded.collectAsState()

    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var media by remember { mutableStateOf<ExtractedMedia?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var selectedTrack by remember { mutableStateOf<ExtractedCaptionTrack?>(null) }
    var cues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var loadingCues by remember { mutableStateOf(false) }
    val translatedMap = remember { mutableStateMapOf<String, String>() }
    var activeCueIdx by remember { mutableIntStateOf(-1) }
    var audioOnly by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var retried403 by remember { mutableStateOf(false) }

    // Live drag state (persisted on drag end to avoid spamming DataStore every frame)
    var draggingSub by remember { mutableStateOf(false) }
    var dragOffsetX by remember { mutableFloatStateOf(settings.ytSubOffsetX) }
    var dragOffsetY by remember { mutableFloatStateOf(settings.ytSubOffsetY) }
    LaunchedEffect(settings.ytSubOffsetX, settings.ytSubOffsetY, draggingSub) {
        if (!draggingSub) {
            dragOffsetX = settings.ytSubOffsetX
            dragOffsetY = settings.ytSubOffsetY
        }
    }

    // Sheets
    var showTargetPicker by remember { mutableStateOf(false) }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    var customizeTab by remember { mutableIntStateOf(0) } // 0=Position, 1=Style, 2=Playback
    var showTracksSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    // Keep ExoPlayer synced with persisted playback speed & repeat setting
    LaunchedEffect(settings.ytPlaybackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(settings.ytPlaybackSpeed.coerceIn(0.25f, 3.0f))
    }
    LaunchedEffect(settings.ytRepeatVideo) {
        exoPlayer.repeatMode = if (settings.ytRepeatVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    fun loadTrack(track: ExtractedCaptionTrack) {
        selectedTrack = track
        loadingCues = true
        activeCueIdx = -1
        scope.launch {
            NewPipeYouTubeEngine.fetchCues(track)
                .onSuccess { list ->
                    cues = list
                    translatedMap.clear()
                }
                .onFailure { err ->
                    cues = emptyList()
                    viewModel.notify("Captions failed: ${err.message}")
                }
            loadingCues = false
        }
    }

    fun extractAndPlay(rawUrl: String, isRetry: Boolean = false) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        loading = true
        errorMsg = null
        if (!isRetry) retried403 = false
        scope.launch {
            NewPipeYouTubeEngine.extract(trimmed)
                .onSuccess { extracted ->
                    media = extracted
                    val playUrl = if (audioOnly) {
                        extracted.audioStreamUrl ?: extracted.hlsUrl ?: extracted.videoStreamUrl
                    } else {
                        extracted.bestPlayableUrl
                    }
                    if (playUrl != null) {
                        val pos = if (isRetry) exoPlayer.currentPosition else 0L
                        exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(playUrl)))
                        exoPlayer.prepare()
                        if (pos > 0L) exoPlayer.seekTo(pos)
                        exoPlayer.playbackParameters = PlaybackParameters(latestSettings.ytPlaybackSpeed.coerceIn(0.25f, 3.0f))
                        exoPlayer.repeatMode = if (latestSettings.ytRepeatVideo) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                        exoPlayer.playWhenReady = true
                    } else {
                        errorMsg = "No playable stream URL returned."
                    }

                    val preferred = NewPipeYouTubeEngine.pickPreferredTrack(
                        extracted.captionTracks,
                        latestSettings.sourceLang
                    )
                    if (preferred != null) loadTrack(preferred)
                    else {
                        selectedTrack = null
                        cues = emptyList()
                    }
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "Extraction failed. Try overlay fallback."
                }
            loading = false
        }
    }

    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank()) extractAndPlay(initialUrl)
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val m = media
                if (!retried403 && m != null) {
                    retried403 = true
                    viewModel.notify("Refreshing stream…")
                    extractAndPlay(m.sourceUrl, isRetry = true)
                } else {
                    errorMsg = "Playback error: ${error.localizedMessage ?: "try Audio Only or Overlay"}"
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val activity = context as? Activity
            if (isFullscreen) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(settings.targetLang) {
        translatedMap.clear()
    }

    // Poll player clock with user timing offset
    LaunchedEffect(cues, exoPlayer) {
        if (cues.isEmpty()) return@LaunchedEffect
        while (true) {
            val syncedPos = (exoPlayer.currentPosition + latestSettings.ytSubSyncOffsetMs).coerceAtLeast(0L)
            val idx = SubtitleParser.findActiveCueIndex(cues, syncedPos)
            if (idx != activeCueIdx) {
                activeCueIdx = idx
                if (idx >= 0 && !isFullscreen && latestSettings.ytAutoScrollTranscript) {
                    runCatching { listState.animateScrollToItem((idx - 1).coerceAtLeast(0)) }
                }
            }
            delay(100L)
        }
    }

    // Look-ahead pre-translator (active + next 8 cues)
    LaunchedEffect(activeCueIdx, cues, settings.targetLang, settings.translationMode) {
        if (cues.isEmpty()) return@LaunchedEffect
        val start = activeCueIdx.coerceAtLeast(0)
        val end = (start + 9).coerceAtMost(cues.size)
        val srcLang = selectedTrack?.languageTag ?: settings.sourceLang
        val tgtLang = settings.targetLang
        for (i in start until end) {
            val key = "$tgtLang|$i"
            if (translatedMap.containsKey(key)) continue
            val text = cues[i].text
            if (text.isBlank()) continue
            val tr = viewModel.translateDirectText(text, srcLang, tgtLang)
            if (tr.isNotBlank()) translatedMap[key] = tr
        }
    }

    fun toggleFullscreen() {
        val next = !isFullscreen
        isFullscreen = next
        val activity = context as? Activity
        activity?.requestedOrientation = if (next) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    fun buildSessionSnapshot(): TranscriptSession? {
        val m = media ?: return null
        if (cues.isEmpty()) return null
        val srcLang = selectedTrack?.languageTag ?: settings.sourceLang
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

    val activeCue = cues.getOrNull(activeCueIdx)
    val activeTranslated = activeCue?.let { translatedMap["${settings.targetLang}|${it.index}"].orEmpty() }.orEmpty()
    val targetShort = LanguageCatalog.findByCode(settings.targetLang).code.uppercase()
    val textAlign = when (settings.ytSubAlign) {
        "LEFT" -> TextAlign.Start
        "RIGHT" -> TextAlign.End
        else -> TextAlign.Center
    }
    val colAlign = when (settings.ytSubAlign) {
        "LEFT" -> Alignment.Start
        "RIGHT" -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val subColor = parseColorSafe(settings.ytSubTextColorHex, Color.White)
    val origColor = parseColorSafe(settings.ytSubOriginalColorHex, Color(0xFFD4D4D8))
    val subShadow = if (settings.ytSubShadow) {
        Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1.5f), blurRadius = 4f)
    } else null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else MaterialTheme.colorScheme.background)
    ) {
        // Minimal Lucide Top Bar
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(LucideIcons.ArrowLeft, contentDescription = "Back", modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Player",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                if (cues.isNotEmpty()) {
                    IconButton(
                        onClick = { buildSessionSnapshot()?.let(viewModel::saveSession) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(LucideIcons.Save, contentDescription = "Save", modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = { showExportSheet = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(LucideIcons.Download, contentDescription = "Export", modifier = Modifier.size(17.dp))
                    }
                }
                IconButton(
                    onClick = { showCustomizeSheet = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(LucideIcons.SlidersHorizontal, contentDescription = "Customize", modifier = Modifier.size(17.dp))
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

            // Compact inline URL bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        LucideIcons.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (urlInput.isEmpty()) {
                            Text(
                                "Paste YouTube, Shorts or PeerTube URL",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onBackground
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (urlInput.isNotEmpty()) {
                        Icon(
                            LucideIcons.X,
                            contentDescription = "Clear",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { urlInput = "" }
                        )
                    } else {
                        Icon(
                            LucideIcons.ClipboardPaste,
                            contentDescription = "Paste",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = cb.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                    val extracted = SubtitleParser.extractUrl(clip) ?: clip
                                    if (extracted.isNotBlank()) {
                                        urlInput = extracted
                                        extractAndPlay(extracted)
                                    }
                                }
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = urlInput.isNotBlank() && !loading) {
                            extractAndPlay(urlInput)
                        },
                    color = if (urlInput.isNotBlank()) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.8.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text(
                                "Load",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (urlInput.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Video Player + Freely Repositionable Subtitle Stage
        if (media != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFullscreen) Modifier.weight(1f)
                        else Modifier.aspectRatio(16f / 9f)
                    )
                    .background(Color.Black)
            ) {
                val frameW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val frameH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Minimal top-right controls overlay (Fullscreen + Customize + Lock)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                viewModel.updateSettings { it.copy(ytSubLocked = !it.ytSubLocked) }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (settings.ytSubLocked) LucideIcons.Lock else LucideIcons.Move,
                                contentDescription = "Toggle drag lock",
                                tint = if (settings.ytSubLocked) VoxColors.Accent else Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showCustomizeSheet = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                LucideIcons.SlidersHorizontal,
                                contentDescription = "Customize subtitles",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { toggleFullscreen() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (isFullscreen) LucideIcons.Minimize2 else LucideIcons.Maximize2,
                                contentDescription = "Fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                // Live draggable, customizable bilingual subtitle box
                val hasContent = activeCue != null && (
                    (settings.ytSubShowOriginal && activeCue.text.isNotBlank()) ||
                        (settings.ytSubShowTranslated && activeTranslated.isNotBlank())
                    )
                if (hasContent && activeCue != null) {
                    val curOffX = if (draggingSub) dragOffsetX else settings.ytSubOffsetX
                    val curOffY = if (draggingSub) dragOffsetY else settings.ytSubOffsetY
                    val showGuide = draggingSub

                    val maxBoxW = maxWidth * (settings.ytSubWidthPct.coerceIn(45, 98) / 100f)

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset {
                                IntOffset(
                                    x = (curOffX * frameW).roundToInt(),
                                    y = (curOffY * frameH).roundToInt()
                                )
                            }
                            .widthIn(max = maxBoxW)
                            .then(
                                if (!settings.ytSubLocked) {
                                    Modifier
                                        .pointerInput(Unit) {
                                            detectTapGestures(
                                                onDoubleTap = {
                                                    dragOffsetX = 0f
                                                    dragOffsetY = -0.08f
                                                    viewModel.updateSettings {
                                                        it.copy(ytSubOffsetX = 0f, ytSubOffsetY = -0.08f)
                                                    }
                                                    viewModel.notify("Subtitle position reset")
                                                }
                                            )
                                        }
                                        .pointerInput(frameW, frameH) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    draggingSub = true
                                                    dragOffsetX = latestSettings.ytSubOffsetX
                                                    dragOffsetY = latestSettings.ytSubOffsetY
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    val rawX = dragOffsetX + dragAmount.x / frameW
                                                    // Gentle snap to exact horizontal center
                                                    dragOffsetX = if (abs(rawX) < 0.025f) 0f else rawX.coerceIn(-0.42f, 0.42f)
                                                    dragOffsetY = (dragOffsetY + dragAmount.y / frameH).coerceIn(-0.82f, 0.02f)
                                                },
                                                onDragEnd = {
                                                    draggingSub = false
                                                    val finalX = dragOffsetX
                                                    val finalY = dragOffsetY
                                                    viewModel.updateSettings {
                                                        it.copy(ytSubOffsetX = finalX, ytSubOffsetY = finalY)
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggingSub = false
                                                }
                                            )
                                        }
                                } else Modifier
                            )
                            .background(
                                color = if (settings.ytSubBgOpacity > 0.01f) {
                                    Color.Black.copy(alpha = settings.ytSubBgOpacity.coerceIn(0f, 1f))
                                } else Color.Transparent,
                                shape = RoundedCornerShape(settings.ytSubCornerRadius.dp)
                            )
                            .then(
                                if (showGuide) {
                                    Modifier.border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.7f),
                                        RoundedCornerShape(settings.ytSubCornerRadius.dp)
                                    )
                                } else Modifier
                            )
                            .padding(
                                horizontal = settings.ytSubPaddingH.dp,
                                vertical = (settings.ytSubPaddingH / 2).coerceIn(2, 8).dp
                            ),
                        horizontalAlignment = colAlign
                    ) {
                        if (settings.ytSubShowOriginal && activeCue.text.isNotBlank()) {
                            Text(
                                text = activeCue.text,
                                style = TextStyle(
                                    fontSize = (settings.ytSubFontSizeSp - 2f).coerceAtLeast(8f).sp,
                                    lineHeight = ((settings.ytSubFontSizeSp - 2f).coerceAtLeast(8f) + settings.ytSubLineSpacingSp + 2f).sp,
                                    fontWeight = FontWeight.Normal,
                                    color = origColor,
                                    shadow = subShadow
                                ),
                                textAlign = textAlign,
                                maxLines = settings.ytSubMaxLines,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (settings.ytSubShowTranslated && activeTranslated.isNotBlank()) {
                            Text(
                                text = activeTranslated,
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

                    // Tiny center-snap coordinate badge only while dragging
                    if (draggingSub) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp),
                            color = Color.Black.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "X ${(curOffX * 100).roundToInt()}% · Y ${(-curOffY * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        if (!isFullscreen) {
            errorMsg?.let { err ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, VoxColors.Crimson.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(err, style = MaterialTheme.typography.bodyMedium, color = VoxColors.Crimson)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiniActionButton(
                                label = "Mic overlay",
                                icon = LucideIcons.Mic,
                                onClick = { onSwitchToOverlayFallback(AudioSourceMode.MICROPHONE) }
                            )
                            MiniActionButton(
                                label = "Open YouTube",
                                icon = LucideIcons.ExternalLink,
                                onClick = { viewModel.launchYouTubeApp() }
                            )
                        }
                    }
                }
            }

            // Video meta + single compact Lucide toolbar
            media?.let { m ->
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        text = m.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(m.uploaderName.ifBlank { "Video" })
                            if (cues.isNotEmpty()) append(" · ${cues.size} lines")
                            if (settings.ytSubSyncOffsetMs != 0L) {
                                append(" · sync ${String.format(Locale.US, "%+.1fs", settings.ytSubSyncOffsetMs / 1000f)}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ToolbarPill(
                            label = "To $targetShort",
                            icon = LucideIcons.Globe,
                            onClick = { showTargetPicker = true }
                        )
                        ToolbarPill(
                            label = "${String.format(Locale.US, "%.2f", settings.ytPlaybackSpeed).trimEnd('0').trimEnd('.')}x",
                            icon = LucideIcons.Gauge,
                            onClick = {
                                customizeTab = 2
                                showCustomizeSheet = true
                            }
                        )
                        ToolbarPill(
                            label = selectedTrack?.displayName?.take(14) ?: "No CC",
                            icon = LucideIcons.Captions,
                            onClick = { if (m.captionTracks.isNotEmpty()) showTracksSheet = true }
                        )
                        ToolbarPill(
                            label = if (audioOnly) "Audio" else "Video",
                            icon = if (audioOnly) LucideIcons.Headphones else LucideIcons.Tv,
                            active = audioOnly,
                            onClick = {
                                val next = !audioOnly
                                audioOnly = next
                                val streamUrl = if (next) m.audioStreamUrl ?: m.hlsUrl ?: m.videoStreamUrl
                                else m.bestPlayableUrl
                                streamUrl?.let { u ->
                                    val pos = exoPlayer.currentPosition
                                    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(u)))
                                    exoPlayer.prepare()
                                    exoPlayer.seekTo(pos)
                                    exoPlayer.playWhenReady = true
                                }
                            }
                        )
                        ToolbarPill(
                            label = if (settings.ytSubLocked) "Locked" else "Drag",
                            icon = if (settings.ytSubLocked) LucideIcons.Lock else LucideIcons.Move,
                            active = settings.ytSubLocked,
                            onClick = { viewModel.updateSettings { it.copy(ytSubLocked = !it.ytSubLocked) } }
                        )
                        ToolbarPill(
                            label = "Style",
                            icon = LucideIcons.SlidersHorizontal,
                            onClick = {
                                customizeTab = 1
                                showCustomizeSheet = true
                            }
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            }

            // Transcript / Empty state
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading || loadingCues -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                if (loading) "Loading stream…" else "Loading captions…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    media == null -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    LucideIcons.CirclePlay,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                "Direct video player",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                "Paste a link above or share a video to VoxLive. Subtitles load directly without screen capture and can be dragged anywhere on the frame.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    cues.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                LucideIcons.AudioLines,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp)
                            )
                            Text("No built-in captions", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Use floating mic or app-audio captions to transcribe this video live.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            MiniActionButton(
                                label = "Start mic overlay",
                                icon = LucideIcons.Mic,
                                filled = true,
                                onClick = { onSwitchToOverlayFallback(AudioSourceMode.MICROPHONE) }
                            )
                        }
                    }
                    else -> {
                        val compact = settings.ytCompactTranscript
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            itemsIndexed(cues, key = { _, c -> c.index }) { idx, cue ->
                                val isActive = idx == activeCueIdx
                                val tr = translatedMap["${settings.targetLang}|${cue.index}"].orEmpty()
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (isActive) MaterialTheme.colorScheme.surfaceVariant
                                                else Color.Transparent
                                            )
                                            .clickable {
                                                exoPlayer.seekTo(cue.startMs)
                                                exoPlayer.playWhenReady = true
                                            }
                                            .padding(
                                                horizontal = 12.dp,
                                                vertical = if (compact) 6.dp else 9.dp
                                            ),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = TranscriptExporter.formatTimecode(cue.startMs, '.').substring(3, 8),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActive) VoxColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .width(40.dp)
                                                .padding(top = 2.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            if (settings.ytSubShowOriginal) {
                                                Text(
                                                    text = cue.text,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontSize = if (compact) 11.5.sp else 12.5.sp,
                                                        lineHeight = if (compact) 15.sp else 17.sp
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (tr.isNotBlank() && settings.ytSubShowTranslated) {
                                                Text(
                                                    text = tr,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontSize = if (compact) 12.5.sp else 13.5.sp,
                                                        lineHeight = if (compact) 16.sp else 18.sp,
                                                        fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal
                                                    ),
                                                    color = MaterialTheme.colorScheme.onBackground
                                                )
                                            }
                                        }
                                        Icon(
                                            LucideIcons.Volume2,
                                            contentDescription = "Speak",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    viewModel.speak(
                                                        tr.ifBlank { cue.text },
                                                        if (tr.isNotBlank()) settings.targetLang
                                                        else (selectedTrack?.languageTag ?: settings.sourceLang)
                                                    )
                                                }
                                                .padding(6.dp)
                                        )
                                        Icon(
                                            LucideIcons.Copy,
                                            contentDescription = "Copy",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    viewModel.copyText(if (tr.isNotBlank()) "${cue.text}\n$tr" else cue.text)
                                                }
                                                .padding(6.dp)
                                        )
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full Customize Sheet (Position / Style / Playback)
    if (showCustomizeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCustomizeSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = null
        ) {
            SubtitleCustomizeSheetContent(
                settings = settings,
                activeTab = customizeTab,
                onTabChange = { customizeTab = it },
                onUpdate = viewModel::updateSettings,
                onToggleAudioOnly = {
                    val m = media ?: return@SubtitleCustomizeSheetContent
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
                },
                audioOnly = audioOnly,
                isFullscreen = isFullscreen,
                onToggleFullscreen = {
                    showCustomizeSheet = false
                    toggleFullscreen()
                },
                onClose = { showCustomizeSheet = false }
            )
        }
    }

    // Caption Track Picker Sheet
    if (showTracksSheet && media != null) {
        ModalBottomSheet(
            onDismissRequest = { showTracksSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("Caption tracks", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                media!!.captionTracks.forEach { track ->
                    val selected = selectedTrack?.id == track.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                            .clickable {
                                showTracksSheet = false
                                loadTrack(track)
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            track.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(LucideIcons.Check, null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }

    if (showTargetPicker) {
        LanguagePickerSheet(
            title = "Translate to",
            selectedCode = settings.targetLang,
            favoriteCodes = settings.favoriteLangs,
            includeAuto = false,
            downloadedMlKitCodes = mlKitDownloaded,
            onSelect = viewModel::setTargetLang,
            onDismiss = { showTargetPicker = false }
        )
    }

    if (showExportSheet) {
        ModalBottomSheet(
            onDismissRequest = { showExportSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Export subtitles", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                ExportFormat.entries.forEach { fmt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .clickable {
                                showExportSheet = false
                                buildSessionSnapshot()?.let { viewModel.exportAndShareSession(it, fmt) }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            ".${fmt.extension.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(50.dp)
                        )
                        Text(fmt.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Icon(LucideIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtitleCustomizeSheetContent(
    settings: AppSettings,
    activeTab: Int,
    onTabChange: (Int) -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    audioOnly: Boolean,
    onToggleAudioOnly: () -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onClose: () -> Unit
) {
    val tabs = listOf("Position", "Style", "Playback")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Subtitle & player", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.X, contentDescription = "Close", modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(10.dp))

        // Segmented Lucide tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val sel = activeTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { onTabChange(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> {
                    Text(
                        "Drag subtitles directly on the video frame, or double-tap them to center. Use presets below for exact placement.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // 5 Vertical snap presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Top" to -0.78f,
                            "Upper" to -0.58f,
                            "Mid" to -0.38f,
                            "Lower" to -0.18f,
                            "Bottom" to -0.05f
                        ).forEach { (label, yVal) ->
                            val active = abs(settings.ytSubOffsetY - yVal) < 0.04f
                            ChoicePill(
                                label = label,
                                active = active,
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdate { it.copy(ytSubOffsetY = yVal) } }
                            )
                        }
                    }

                    SheetSlider(
                        label = "Horizontal (X)",
                        valueText = "${(settings.ytSubOffsetX * 100).roundToInt()}%",
                        value = settings.ytSubOffsetX,
                        range = -0.42f..0.42f,
                        onChange = { v -> onUpdate { it.copy(ytSubOffsetX = v) } }
                    )
                    SheetSlider(
                        label = "Vertical from bottom (Y)",
                        valueText = "${(-settings.ytSubOffsetY * 100).roundToInt()}%",
                        value = -settings.ytSubOffsetY,
                        range = -0.02f..0.82f,
                        onChange = { v -> onUpdate { it.copy(ytSubOffsetY = -v) } }
                    )
                    SheetSlider(
                        label = "Max width",
                        valueText = "${settings.ytSubWidthPct}%",
                        value = settings.ytSubWidthPct.toFloat(),
                        range = 45f..98f,
                        onChange = { v -> onUpdate { it.copy(ytSubWidthPct = v.roundToInt()) } }
                    )

                    // Horizontal text alignment
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Align", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        listOf("LEFT" to "Left", "CENTER" to "Center", "RIGHT" to "Right").forEach { (k, lbl) ->
                            ChoicePill(
                                label = lbl,
                                active = settings.ytSubAlign == k,
                                onClick = { onUpdate { it.copy(ytSubAlign = k) } }
                            )
                        }
                    }

                    SheetSwitch(
                        label = "Lock position on video",
                        checked = settings.ytSubLocked,
                        onChange = { v -> onUpdate { it.copy(ytSubLocked = v) } }
                    )

                    MiniActionButton(
                        label = "Reset position",
                        icon = LucideIcons.RotateCcw,
                        onClick = {
                            onUpdate {
                                it.copy(ytSubOffsetX = 0f, ytSubOffsetY = -0.08f, ytSubWidthPct = 88, ytSubAlign = "CENTER")
                            }
                        }
                    )
                }

                1 -> {
                    // Live miniature preview
                    val previewBg = if (settings.ytSubBgOpacity > 0.01f) Color.Black.copy(alpha = settings.ytSubBgOpacity) else Color.Transparent
                    val previewColor = parseColorSafe(settings.ytSubTextColorHex)
                    val previewShadow = if (settings.ytSubShadow) Shadow(Color.Black.copy(0.85f), Offset(0f, 1.5f), 4f) else null
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .background(Color(0xFF1E1E22), RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .background(previewBg, RoundedCornerShape(settings.ytSubCornerRadius.dp))
                                .padding(horizontal = settings.ytSubPaddingH.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (settings.ytSubShowOriginal) {
                                Text(
                                    "Original subtitle preview",
                                    style = TextStyle(
                                        fontSize = (settings.ytSubFontSizeSp - 2f).coerceAtLeast(8f).sp,
                                        color = parseColorSafe(settings.ytSubOriginalColorHex),
                                        shadow = previewShadow
                                    )
                                )
                            }
                            if (settings.ytSubShowTranslated) {
                                Text(
                                    "Translated caption line",
                                    style = TextStyle(
                                        fontSize = settings.ytSubFontSizeSp.sp,
                                        fontWeight = if (settings.ytSubBold) FontWeight.SemiBold else FontWeight.Medium,
                                        color = previewColor,
                                        shadow = previewShadow
                                    )
                                )
                            }
                        }
                    }

                    SheetSlider(
                        label = "Font size",
                        valueText = "${String.format(Locale.US, "%.1f", settings.ytSubFontSizeSp)} sp",
                        value = settings.ytSubFontSizeSp,
                        range = 8.5f..24f,
                        onChange = { v -> onUpdate { it.copy(ytSubFontSizeSp = (v * 2f).roundToInt() / 2f) } }
                    )
                    SheetSlider(
                        label = "Background opacity",
                        valueText = "${(settings.ytSubBgOpacity * 100).roundToInt()}%",
                        value = settings.ytSubBgOpacity,
                        range = 0f..1f,
                        onChange = { v -> onUpdate { it.copy(ytSubBgOpacity = v) } }
                    )
                    SheetSlider(
                        label = "Max lines",
                        valueText = "${settings.ytSubMaxLines}",
                        value = settings.ytSubMaxLines.toFloat(),
                        range = 1f..4f,
                        steps = 2,
                        onChange = { v -> onUpdate { it.copy(ytSubMaxLines = v.roundToInt().coerceIn(1, 4)) } }
                    )
                    SheetSlider(
                        label = "Line spacing",
                        valueText = "${String.format(Locale.US, "%.1f", settings.ytSubLineSpacingSp)} sp",
                        value = settings.ytSubLineSpacingSp,
                        range = 0f..6f,
                        onChange = { v -> onUpdate { it.copy(ytSubLineSpacingSp = (v * 2f).roundToInt() / 2f) } }
                    )
                    SheetSlider(
                        label = "Corner radius",
                        valueText = "${settings.ytSubCornerRadius} dp",
                        value = settings.ytSubCornerRadius.toFloat(),
                        range = 0f..14f,
                        onChange = { v -> onUpdate { it.copy(ytSubCornerRadius = v.roundToInt()) } }
                    )
                    SheetSlider(
                        label = "Horizontal padding",
                        valueText = "${settings.ytSubPaddingH} dp",
                        value = settings.ytSubPaddingH.toFloat(),
                        range = 2f..16f,
                        onChange = { v -> onUpdate { it.copy(ytSubPaddingH = v.roundToInt()) } }
                    )

                    // Text color swatches
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Text color", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        SUBTITLE_SWATCHES.forEach { (hex, _) ->
                            val selected = settings.ytSubTextColorHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(parseColorSafe(hex))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) VoxColors.Accent else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    )
                                    .clickable { onUpdate { it.copy(ytSubTextColorHex = hex) } }
                            )
                        }
                    }

                    SheetSwitch("Show original line", settings.ytSubShowOriginal) { v -> onUpdate { it.copy(ytSubShowOriginal = v) } }
                    SheetSwitch("Show translated line", settings.ytSubShowTranslated) { v -> onUpdate { it.copy(ytSubShowTranslated = v) } }
                    SheetSwitch("Bold translated text", settings.ytSubBold) { v -> onUpdate { it.copy(ytSubBold = v) } }
                    SheetSwitch("Drop shadow", settings.ytSubShadow) { v -> onUpdate { it.copy(ytSubShadow = v) } }

                    MiniActionButton(
                        label = "Reset style",
                        icon = LucideIcons.RotateCcw,
                        onClick = {
                            onUpdate {
                                it.copy(
                                    ytSubFontSizeSp = 12.5f,
                                    ytSubBgOpacity = 0.72f,
                                    ytSubTextColorHex = "#FFFFFF",
                                    ytSubOriginalColorHex = "#D4D4D8",
                                    ytSubShowOriginal = true,
                                    ytSubShowTranslated = true,
                                    ytSubBold = false,
                                    ytSubShadow = true,
                                    ytSubMaxLines = 2,
                                    ytSubLineSpacingSp = 1.0f,
                                    ytSubPaddingH = 8,
                                    ytSubCornerRadius = 6
                                )
                            }
                        }
                    )
                }

                2 -> {
                    SheetSlider(
                        label = "Playback speed",
                        valueText = "${String.format(Locale.US, "%.2f", settings.ytPlaybackSpeed)}x",
                        value = settings.ytPlaybackSpeed,
                        range = 0.25f..3.0f,
                        onChange = { v ->
                            val snapped = (v * 20f).roundToInt() / 20f
                            onUpdate { it.copy(ytPlaybackSpeed = snapped.coerceIn(0.25f, 3.0f)) }
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f).forEach { spd ->
                            ChoicePill(
                                label = "${String.format(Locale.US, "%.2f", spd).trimEnd('0').trimEnd('.')}x",
                                active = abs(settings.ytPlaybackSpeed - spd) < 0.02f,
                                onClick = { onUpdate { it.copy(ytPlaybackSpeed = spd) } }
                            )
                        }
                    }

                    SheetSlider(
                        label = "Subtitle timing sync",
                        valueText = String.format(Locale.US, "%+.1fs", settings.ytSubSyncOffsetMs / 1000f),
                        value = settings.ytSubSyncOffsetMs / 1000f,
                        range = -5.0f..5.0f,
                        onChange = { v ->
                            val ms = ((v * 10f).roundToInt() * 100L).coerceIn(-5000L, 5000L)
                            onUpdate { it.copy(ytSubSyncOffsetMs = ms) }
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(-1000L to "-1s", -500L to "-0.5s", 0L to "Reset", 500L to "+0.5s", 1000L to "+1s").forEach { (delta, lbl) ->
                            ChoicePill(
                                label = lbl,
                                active = delta == 0L && settings.ytSubSyncOffsetMs == 0L,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onUpdate {
                                        val next = if (delta == 0L) 0L else (it.ytSubSyncOffsetMs + delta).coerceIn(-5000L, 5000L)
                                        it.copy(ytSubSyncOffsetMs = next)
                                    }
                                }
                            )
                        }
                    }

                    SheetSwitch("Audio only stream", audioOnly) { onToggleAudioOnly() }
                    SheetSwitch("Loop / repeat video", settings.ytRepeatVideo) { v -> onUpdate { it.copy(ytRepeatVideo = v) } }
                    SheetSwitch("Auto-scroll transcript", settings.ytAutoScrollTranscript) { v -> onUpdate { it.copy(ytAutoScrollTranscript = v) } }
                    SheetSwitch("Compact transcript rows", settings.ytCompactTranscript) { v -> onUpdate { it.copy(ytCompactTranscript = v) } }

                    MiniActionButton(
                        label = if (isFullscreen) "Exit fullscreen" else "Enter fullscreen",
                        icon = if (isFullscreen) LucideIcons.Minimize2 else LucideIcons.Maximize2,
                        onClick = onToggleFullscreen
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .border(
                1.dp,
                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(13.dp)
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
            maxLines = 1
        )
    }
}

@Composable
private fun ChoicePill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(30.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .border(
                1.dp,
                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun MiniActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    filled: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .border(
                1.dp,
                if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(14.dp)
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (filled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun SheetSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier.height(26.dp)
        )
    }
}

@Composable
private fun SheetSwitch(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline
            )
        )
    }
}
