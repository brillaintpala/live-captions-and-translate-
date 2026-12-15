package com.voxlive.captions.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.CaptureStatus
import com.voxlive.captions.data.model.DisplayMode
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.data.model.SpeechEngineMode
import com.voxlive.captions.engine.text.ExportFormat
import com.voxlive.captions.ui.components.CaptionCard
import com.voxlive.captions.ui.components.LanguagePairBar
import com.voxlive.captions.ui.components.LanguagePickerSheet
import com.voxlive.captions.ui.components.LatencyBadge
import com.voxlive.captions.ui.components.StatusLedPill
import com.voxlive.captions.ui.components.WaveformVisualizer
import com.voxlive.captions.ui.components.YouTubeModeSheet
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.VoxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(
    viewModel: MainViewModel,
    onRequestStart: (AudioSourceMode) -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestYouTubeMode: (AudioSourceMode, openYouTubeApp: Boolean) -> Unit,
    onOpenDirectYouTube: () -> Unit,
    onOpenOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsState()
    val state by viewModel.runtimeState.collectAsState()
    val mlKitDownloaded by viewModel.mlKitDownloaded.collectAsState()
    val quickInput by viewModel.quickInput.collectAsState()
    val quickOutput by viewModel.quickOutput.collectAsState()
    val quickTranslating by viewModel.quickTranslating.collectAsState()

    var showSourcePicker by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showQuickType by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showYouTubeSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val isListening = state.status == CaptureStatus.LISTENING || state.status == CaptureStatus.STARTING
    val isPaused = state.status == CaptureStatus.PAUSED

    LaunchedEffect(state.segments.size, state.partialOriginal, settings.autoScroll) {
        if (settings.autoScroll && (state.segments.isNotEmpty() || state.partialOriginal.isNotBlank())) {
            val lastIndex = (state.segments.size - 1 + if (state.partialOriginal.isNotBlank()) 1 else 0).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(lastIndex) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp)
    ) {
        // Top studio header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "VoxLive",
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 23.sp),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    StatusLedPill(
                        status = state.status,
                        label = when (state.status) {
                            CaptureStatus.LISTENING -> "LIVE"
                            CaptureStatus.STARTING -> "INIT"
                            CaptureStatus.PAUSED -> "PAUSED"
                            CaptureStatus.ERROR -> "ERR"
                            CaptureStatus.IDLE -> "READY"
                        }
                    )
                }
                if (state.statusMessage.isNotBlank() || state.activeSpeechEngine.isNotBlank()) {
                    Text(
                        text = state.statusMessage.ifBlank { state.activeSpeechEngine },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            if (state.segments.isNotEmpty()) {
                IconButton(onClick = { showExportSheet = true }) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = "Export session")
                }
                IconButton(onClick = { viewModel.clearLiveFeed() }) {
                    Icon(Icons.Rounded.ClearAll, contentDescription = "Clear feed")
                }
            }
            FilledTonalIconButton(
                onClick = onRequestOverlay,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureInPictureAlt,
                    contentDescription = "Floating caption overlay",
                    tint = if (state.isOverlayVisible) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Language pair selector
        LanguagePairBar(
            sourceLang = settings.sourceLang,
            targetLang = settings.targetLang,
            onPickSource = { showSourcePicker = true },
            onPickTarget = { showTargetPicker = true },
            onSwap = { viewModel.swapLanguages() }
        )

        // One-tap YouTube Live Translate launcher banner
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { showYouTubeSheet = true },
            color = Color(0xFFFF0033).copy(alpha = 0.12f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFFF2B55).copy(alpha = 0.38f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFFF0033)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Watch YouTube with Live Subtitles",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Direct NewPipe player (no screen capture) + floating subtitles",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Text(
                    text = "OPEN →",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFF4D6D),
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Error banner if any
        AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                color = VoxColors.Crimson.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, VoxColors.Crimson.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = VoxColors.Crimson,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.dismissError() }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = VoxColors.Crimson)
                    }
                }
            }
        }

        // Quick mode ribbon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = settings.audioSource == AudioSourceMode.MICROPHONE,
                onClick = {
                    if (settings.audioSource != AudioSourceMode.MICROPHONE) {
                        viewModel.setAudioSource(AudioSourceMode.MICROPHONE)
                    }
                },
                leadingIcon = { Icon(Icons.Rounded.Mic, null, Modifier.size(16.dp)) },
                label = { Text("Mic") }
            )
            FilterChip(
                selected = settings.audioSource == AudioSourceMode.INTERNAL_AUDIO,
                onClick = {
                    viewModel.setAudioSource(AudioSourceMode.INTERNAL_AUDIO)
                    if (isListening) onRequestStart(AudioSourceMode.INTERNAL_AUDIO)
                },
                leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, Modifier.size(16.dp)) },
                label = { Text("App Audio") }
            )
            FilterChip(
                selected = settings.speechEngine == SpeechEngineMode.VOSK_OFFLINE,
                onClick = {
                    val next = when (settings.speechEngine) {
                        SpeechEngineMode.ANDROID_FAST -> SpeechEngineMode.ANDROID_ON_DEVICE
                        SpeechEngineMode.ANDROID_ON_DEVICE -> SpeechEngineMode.VOSK_OFFLINE
                        SpeechEngineMode.VOSK_OFFLINE -> SpeechEngineMode.ANDROID_FAST
                    }
                    viewModel.setSpeechEngine(next)
                },
                label = { Text(settings.speechEngine.label) }
            )
            FilterChip(
                selected = false,
                onClick = {
                    val next = when (settings.displayMode) {
                        DisplayMode.BILINGUAL -> DisplayMode.TRANSLATED_ONLY
                        DisplayMode.TRANSLATED_ONLY -> DisplayMode.ORIGINAL_ONLY
                        DisplayMode.ORIGINAL_ONLY -> DisplayMode.BILINGUAL
                    }
                    viewModel.setDisplayMode(next)
                },
                label = { Text(settings.displayMode.label) }
            )
            if (settings.showSpeakerLabels) {
                FilterChip(
                    selected = false,
                    onClick = { viewModel.cycleSpeaker() },
                    leadingIcon = { Icon(Icons.Rounded.Person, null, Modifier.size(15.dp)) },
                    label = { Text("S${state.currentSpeakerIndex + 1}") }
                )
            }
            FilterChip(
                selected = showQuickType,
                onClick = { showQuickType = !showQuickType },
                leadingIcon = { Icon(Icons.Rounded.Keyboard, null, Modifier.size(16.dp)) },
                label = { Text("Type") }
            )
        }

        // Collapsible quick type-and-translate bar
        AnimatedVisibility(visible = showQuickType) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = quickInput,
                            onValueChange = viewModel::onQuickInputChange,
                            placeholder = { Text("Type to translate & speak instantly…") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = viewModel::translateQuickInput,
                            enabled = quickInput.isNotBlank() && !quickTranslating
                        ) {
                            if (quickTranslating) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Send, contentDescription = "Translate", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (quickOutput.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = quickOutput,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { viewModel.speak(quickOutput, settings.targetLang) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak", modifier = Modifier.size(18.dp))
                            }
                            TextButton(onClick = viewModel::clearQuickTranslate) { Text("Clear") }
                        }
                    }
                }
            }
        }

        // Caption stream
        Box(modifier = Modifier.weight(1f)) {
            if (state.segments.isEmpty() && state.partialOriginal.isBlank()) {
                EmptyLiveHero(
                    isListening = isListening,
                    sourceLang = LanguageCatalog.findByCode(settings.sourceLang).name,
                    targetLang = LanguageCatalog.findByCode(settings.targetLang).name,
                    onStartMic = { onRequestStart(AudioSourceMode.MICROPHONE) },
                    onStartAppAudio = {
                        viewModel.setAudioSource(AudioSourceMode.INTERNAL_AUDIO)
                        onRequestStart(AudioSourceMode.INTERNAL_AUDIO)
                    }
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.segments, key = { it.id }) { seg ->
                        CaptionCard(
                            segment = seg,
                            settings = settings,
                            onToggleStar = { viewModel.toggleStarLiveSegment(seg.id) },
                            onCopy = {
                                val text = if (seg.translatedText.isNotBlank()) {
                                    "${seg.originalText}\n${seg.translatedText}"
                                } else seg.originalText
                                viewModel.copyText(text)
                            },
                            onSpeak = {
                                val lang = if (seg.translatedText.isNotBlank()) seg.targetLang else seg.sourceLang
                                viewModel.speak(seg.translatedText.ifBlank { seg.originalText }, lang)
                            },
                            onShare = {
                                val text = if (seg.translatedText.isNotBlank()) {
                                    "${seg.originalText}\n→ ${seg.translatedText}"
                                } else seg.originalText
                                viewModel.shareText(text)
                            }
                        )
                    }

                    if (state.partialOriginal.isNotBlank()) {
                        item(key = "live_partial") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "LIVE STREAM",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (state.detectedSourceLang.isNotBlank()) {
                                            Text(
                                                text = "· ${state.detectedSourceLang.uppercase()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.weight(1f))
                                        if (settings.showLatencyBadge && state.lastLatencyMs > 0L) {
                                            LatencyBadge(state.lastLatencyMs, state.activeTranslationEngine)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (settings.displayMode != DisplayMode.TRANSLATED_ONLY) {
                                        Text(
                                            text = state.partialOriginal + " ▌",
                                            fontSize = (settings.captionFontSizeSp - 3f).coerceAtLeast(13f).sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (settings.displayMode != DisplayMode.ORIGINAL_ONLY && state.partialTranslated.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = state.partialTranslated,
                                            fontSize = settings.captionFontSizeSp.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Audio Visualizer + Transport Controls Dock
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 10.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WaveformVisualizer(
                        bars = state.waveformBars,
                        isActive = isListening,
                        modifier = Modifier.weight(1f)
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isListening) "${state.rmsDb.toInt()} dB" else "-- dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (settings.showSoundTags && state.soundTag.isNotBlank() && isListening) {
                            Text(
                                text = state.soundTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isListening || isPaused) {
                        Button(
                            onClick = { if (isPaused) viewModel.resumeLiveService() else viewModel.pauseLiveService() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPaused) VoxColors.Emerald else VoxColors.Amber,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isPaused) "Resume" else "Pause", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { viewModel.stopLiveService() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VoxColors.Crimson,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop & Save", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { onRequestStart(settings.audioSource) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(
                                imageVector = if (settings.audioSource == AudioSourceMode.INTERNAL_AUDIO)
                                    Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (settings.audioSource == AudioSourceMode.INTERNAL_AUDIO)
                                    "Start App Audio Captions" else "Start Live Captions",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSourcePicker) {
        LanguagePickerSheet(
            title = "Spoken Language",
            selectedCode = settings.sourceLang,
            favoriteCodes = settings.favoriteLangs,
            includeAuto = true,
            downloadedMlKitCodes = mlKitDownloaded,
            onSelect = viewModel::setSourceLang,
            onDismiss = { showSourcePicker = false }
        )
    }

    if (showTargetPicker) {
        LanguagePickerSheet(
            title = "Translate To",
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
                Text("Export Live Transcript", style = MaterialTheme.typography.headlineSmall)
                ExportFormat.entries.forEach { fmt ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                showExportSheet = false
                                viewModel.buildLiveSessionSnapshot()?.let { snap ->
                                    viewModel.exportAndShareSession(snap, fmt)
                                }
                            },
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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

    if (showYouTubeSheet) {
        YouTubeModeSheet(
            viewModel = viewModel,
            onOpenOverlayPermission = onOpenOverlayPermission,
            onStartYouTubeMode = onRequestYouTubeMode,
            onOpenDirectPlayer = onOpenDirectYouTube,
            onDismiss = { showYouTubeSheet = false }
        )
    }
}

@Composable
private fun EmptyLiveHero(
    isListening: Boolean,
    sourceLang: String,
    targetLang: String,
    onStartMic: () -> Unit,
    onStartAppAudio: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (isListening) "Listening for $sourceLang…" else "Ultra-Fast Free Live Captions",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Instant streaming transcription & neural translation ($sourceLang → $targetLang). Zero ads, zero API keys, works offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (!isListening) {
            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onStartMic),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Mic, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Live Mic", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onStartAppAudio),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.GraphicEq, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                        Text("App Audio", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    }
}
