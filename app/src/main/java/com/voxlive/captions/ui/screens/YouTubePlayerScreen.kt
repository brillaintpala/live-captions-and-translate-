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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.CaptionSegment
import com.voxlive.captions.data.model.DisplayMode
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
import com.voxlive.captions.ui.theme.VoxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val settings by viewModel.settings.collectAsState()
    val mlKitDownloaded by viewModel.mlKitDownloaded.collectAsState()

    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var media by remember { mutableStateOf<ExtractedMedia?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var selectedTrack by remember { mutableStateOf<ExtractedCaptionTrack?>(null) }
    var cues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var loadingCues by remember { mutableStateOf(false) }
    val translatedMap = remember { mutableStateMapOf<String, String>() } // "${targetLang}|${cueIndex}" -> text
    var activeCueIdx by remember { mutableIntStateOf(-1) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var audioOnly by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var retried403 by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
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
                        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                        exoPlayer.playWhenReady = true
                    } else {
                        errorMsg = "No playable stream URL returned for this video."
                    }

                    val preferred = NewPipeYouTubeEngine.pickPreferredTrack(
                        extracted.captionTracks,
                        settings.sourceLang
                    )
                    if (preferred != null) {
                        loadTrack(preferred)
                    } else {
                        selectedTrack = null
                        cues = emptyList()
                    }
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "Could not extract video. Check link or try Floating Overlay."
                }
            loading = false
        }
    }

    // Auto-extract immediately if launched via Share -> VoxLive
    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank()) {
            extractAndPlay(initialUrl)
        }
    }

    // Attach ExoPlayer error recovery (auto re-extract once when googlevideo URL expires / 403)
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val currentMedia = media
                if (!retried403 && currentMedia != null) {
                    retried403 = true
                    viewModel.notify("Stream expired — refreshing link…")
                    extractAndPlay(currentMedia.sourceUrl, isRetry = true)
                } else {
                    errorMsg = "Playback error: ${error.localizedMessage ?: "try Audio Only or Floating Overlay"}"
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val activity = context as? Activity
            if (isFullscreen) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Clear translation cache map if user changes target language
    LaunchedEffect(settings.targetLang) {
        translatedMap.clear()
    }

    // Poll ExoPlayer clock every 140ms to sync subtitles smoothly & auto-scroll transcript
    LaunchedEffect(cues, exoPlayer) {
        if (cues.isEmpty()) return@LaunchedEffect
        while (true) {
            val idx = SubtitleParser.findActiveCueIndex(cues, exoPlayer.currentPosition)
            if (idx != activeCueIdx) {
                activeCueIdx = idx
                if (idx >= 0 && !isFullscreen) {
                    runCatching { listState.animateScrollToItem((idx - 1).coerceAtLeast(0)) }
                }
            }
            delay(140L)
        }
    }

    // Look-ahead pre-translator: translates active cue + next 8 cues ahead for 0ms subtitle display!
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
            val translated = viewModel.translateDirectText(text, srcLang, tgtLang)
            if (translated.isNotBlank()) {
                translatedMap[key] = translated
            }
        }
    }

    fun toggleFullscreen() {
        val next = !isFullscreen
        isFullscreen = next
        val activity = context as? Activity
        activity?.requestedOrientation = if (next) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    fun buildSessionSnapshot(): TranscriptSession? {
        val m = media ?: return null
        if (cues.isEmpty()) return null
        val srcLang = selectedTrack?.languageTag ?: settings.sourceLang
        val tgtLang = settings.targetLang
        val baseTime = System.currentTimeMillis()
        val segments = cues.map { cue ->
            CaptionSegment(
                id = "yt_${cue.index}",
                originalText = cue.text,
                translatedText = translatedMap["$tgtLang|${cue.index}"].orEmpty(),
                sourceLang = srcLang,
                targetLang = tgtLang,
                timestampMs = baseTime + cue.startMs,
                durationMs = (cue.endMs - cue.startMs).coerceAtLeast(800L),
                speaker = m.uploaderName.ifBlank { "YouTube" }
            )
        }
        return TranscriptSession(
            title = m.title.take(48),
            createdAtMs = baseTime,
            updatedAtMs = baseTime,
            sourceLang = srcLang,
            targetLang = tgtLang,
            audioSource = AudioSourceMode.INTERNAL_AUDIO,
            segments = segments
        )
    }

    val activeCue = cues.getOrNull(activeCueIdx)
    val activeTranslated = activeCue?.let { translatedMap["${settings.targetLang}|${it.index}"].orEmpty() }.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(if (isFullscreen) Color.Black else MaterialTheme.colorScheme.background)
    ) {
        // Header (hidden in fullscreen)
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "YouTube Direct Tunnel",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        "Powered by NewPipeExtractor · No screen capture needed",
                        style = MaterialTheme.typography.labelSmall,
                        color = VoxColors.Emerald
                    )
                }
                if (cues.isNotEmpty()) {
                    IconButton(onClick = {
                        buildSessionSnapshot()?.let { snap ->
                            viewModel.saveSession(snap)
                        }
                    }) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save transcript")
                    }
                    IconButton(onClick = { showExportSheet = true }) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = "Export SRT/VTT")
                    }
                }
            }

            // Paste YouTube / SoundCloud / PeerTube URL bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("Paste YouTube / Shorts / PeerTube link…") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        if (urlInput.isNotEmpty()) {
                            IconButton(onClick = { urlInput = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        } else {
                            IconButton(onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = cb.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                val extracted = SubtitleParser.extractUrl(clip) ?: clip
                                if (extracted.isNotBlank()) {
                                    urlInput = extracted
                                    extractAndPlay(extracted)
                                }
                            }) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { extractAndPlay(urlInput) },
                    enabled = urlInput.isNotBlank() && !loading,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text("Load")
                }
            }
        }

        // Video Player + Synced Bilingual Subtitle Overlay Stage
        if (media != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFullscreen) Modifier.weight(1f)
                        else Modifier.aspectRatio(16f / 9f)
                    )
                    .background(Color.Black)
            ) {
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

                // Fullscreen toggle corner chip
                IconButton(
                    onClick = { toggleFullscreen() },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(34.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                ) {
                    Icon(
                        if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = "Fullscreen",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Live synced bilingual subtitle pill overlaid directly on video
                if (activeCue != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = 14.dp,
                                end = 14.dp,
                                bottom = if (isFullscreen) 42.dp else 34.dp
                            )
                            .background(
                                Color.Black.copy(alpha = settings.overlayOpacity.coerceIn(0.45f, 0.92f)),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (settings.displayMode != DisplayMode.TRANSLATED_ONLY) {
                            Text(
                                text = activeCue.text,
                                fontSize = (settings.overlayFontSizeSp - 2.5f).coerceAtLeast(11f).sp,
                                color = Color(0xFFE2E8F0),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (settings.displayMode != DisplayMode.ORIGINAL_ONLY && activeTranslated.isNotBlank()) {
                            Text(
                                text = activeTranslated,
                                fontSize = settings.overlayFontSizeSp.coerceIn(13f, 28f).sp,
                                fontWeight = FontWeight.Bold,
                                color = VoxColors.Cyan,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (!isFullscreen) {
            // Error card
            errorMsg?.let { err ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    color = VoxColors.Crimson.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, VoxColors.Crimson.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(err, style = MaterialTheme.typography.bodyMedium, color = VoxColors.Crimson)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onSwitchToOverlayFallback(AudioSourceMode.MICROPHONE) }) {
                                Text("Use Mic Overlay")
                            }
                            OutlinedButton(onClick = { viewModel.launchYouTubeApp() }) {
                                Text("Open YouTube")
                            }
                        }
                    }
                }
            }

            // Video info + control chips
            media?.let { m ->
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(
                        text = m.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${m.uploaderName} · Target: ${LanguageCatalog.findByCode(settings.targetLang).name}" +
                            if (cues.isNotEmpty()) " · ${cues.size} cues synced" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val targetShort = LanguageCatalog.findByCode(settings.targetLang).name.substringBefore(" (")
                        FilterChip(
                            selected = false,
                            onClick = { showTargetPicker = true },
                            label = { Text("To: $targetShort") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                                playbackSpeed = next
                                exoPlayer.playbackParameters = PlaybackParameters(next)
                            },
                            label = { Text("${playbackSpeed}x") }
                        )
                        FilterChip(
                            selected = audioOnly,
                            onClick = {
                                val next = !audioOnly
                                audioOnly = next
                                val streamUrl = if (next) {
                                    m.audioStreamUrl ?: m.hlsUrl ?: m.videoStreamUrl
                                } else {
                                    m.bestPlayableUrl
                                }
                                streamUrl?.let { u ->
                                    val pos = exoPlayer.currentPosition
                                    exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(u)))
                                    exoPlayer.prepare()
                                    exoPlayer.seekTo(pos)
                                    exoPlayer.playWhenReady = true
                                }
                            },
                            label = { Text(if (audioOnly) "Audio Only" else "Video") }
                        )
                        m.captionTracks.forEach { track ->
                            FilterChip(
                                selected = selectedTrack?.id == track.id,
                                onClick = { loadTrack(track) },
                                leadingIcon = { Icon(Icons.Rounded.Subtitles, null, Modifier.size(15.dp)) },
                                label = { Text(track.displayName, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            // Transcript list / empty state
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Extracting video & captions via NewPipe…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    loadingCues -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Loading subtitle track…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    media == null -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFFFF2B55), modifier = Modifier.size(48.dp))
                            Text(
                                "Works Without Screen Capture",
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                "Share any YouTube video (Share → VoxLive) or paste a link above. VoxLive uses open-source NewPipeExtractor to tunnel the video & captions directly — no MediaProjection, no mic, no ads.",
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
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = VoxColors.Amber, modifier = Modifier.size(40.dp))
                            Text("No built-in captions on this video", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Switch to VoxLive's Floating Mic or App Audio overlay to transcribe the audio live.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Button(onClick = { onSwitchToOverlayFallback(AudioSourceMode.MICROPHONE) }) {
                                Text("Start Live Mic Captions")
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(cues, key = { _, c -> c.index }) { idx, cue ->
                                val isActive = idx == activeCueIdx
                                val tr = translatedMap["${settings.targetLang}|${cue.index}"].orEmpty()
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            exoPlayer.seekTo(cue.startMs)
                                            exoPlayer.playWhenReady = true
                                        },
                                    color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        width = if (isActive) 1.5.dp else 1.dp,
                                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = TranscriptExporter.formatTimecode(cue.startMs, '.').substring(3, 8),
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.width(42.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cue.text,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (tr.isNotBlank()) {
                                                Text(
                                                    text = tr,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { viewModel.speak(tr.ifBlank { cue.text }, if (tr.isNotBlank()) settings.targetLang else (selectedTrack?.languageTag ?: settings.sourceLang)) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = { viewModel.copyText(if (tr.isNotBlank()) "${cue.text}\n$tr" else cue.text) },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTargetPicker) {
        LanguagePickerSheet(
            title = "Translate Subtitles To",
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
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Export YouTube Subtitles", style = MaterialTheme.typography.headlineSmall)
                ExportFormat.entries.forEach { fmt ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                showExportSheet = false
                                buildSessionSnapshot()?.let { snap ->
                                    viewModel.exportAndShareSession(snap, fmt)
                                }
                            },
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ".${fmt.extension.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(54.dp)
                            )
                            Text(fmt.label, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}
