package com.voxlive.captions.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.engine.ai.CutSegment
import com.voxlive.captions.engine.ai.DubUiState
import com.voxlive.captions.engine.ai.NvidiaNimClient
import com.voxlive.captions.engine.ai.VoiceDownloadState
import com.voxlive.captions.engine.ai.VoicePackManager
import com.voxlive.captions.engine.ai.VoicePackSpec
import com.voxlive.captions.engine.ffmpeg.FfmpegJobState
import com.voxlive.captions.engine.youtube.NewPipeYouTubeEngine
import com.voxlive.captions.ui.theme.LucideIcons
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/**
 * AI Voice Dubbing & Neural Voice Pack Manager Sheet (v1.6.0).
 * - Live NVIDIA NIM (Nemotron 3.5 Lightning / Super / Ultra + MagpieTTS Multilingual w/ live /list_voices)
 * - Offline Sherpa-ONNX v1.13.8 neural voice packs (full espeak-ng + Supertonic-3) with 1-tap Test
 * - Persistent per-video pre-dub cache (survives closing/reopening the app!)
 */
@Composable
internal fun YtAiDubSheetContent(
    settings: AppSettings,
    dubState: DubUiState,
    installedPackIds: Set<String>,
    downloads: Map<String, VoiceDownloadState>,
    hasCues: Boolean,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onDownloadPack: (VoicePackSpec) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDeletePack: (String) -> Unit,
    onTestVoicePack: (VoicePackSpec) -> Unit,
    onTestNvidiaVoice: () -> Unit,
    onStartBatchDub: () -> Unit,
    onCancelBatchDub: () -> Unit,
    onClearCache: () -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var showKey by remember { mutableStateOf(false) }
    var testingKey by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var loadingModels by remember { mutableStateOf(false) }
    var liveModels by remember { mutableStateOf(NvidiaNimClient.LIVE_MODEL_FALLBACKS) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 620.dp)
            .background(YtColors.Surface)
            .verticalScroll(rememberScrollState())
            .padding(top = 14.dp, bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(LucideIcons.Sparkles, null, tint = YtColors.Blue, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("AI Voice Dubbing", color = YtColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.X, null, tint = YtColors.TextSecondary, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = YtColors.Divider)

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StudioToggleRow(
                title = "Enable AI Voice Dubbing",
                subtitle = dubState.statusLabel,
                checked = settings.ytDubEnabled
            ) { on -> onUpdateSettings { it.copy(ytDubEnabled = on) } }

            Text("Dub engine", color = YtColors.TextSecondary, fontSize = 12.sp)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "AUTO" to "Auto (Best)",
                    "NVIDIA" to "NVIDIA Magpie",
                    "SHERPA" to "Offline Neural",
                    "SYSTEM" to "OS TTS"
                ).forEach { (id, label) ->
                    StudioPill(label, settings.ytDubProvider == id) {
                        onUpdateSettings { it.copy(ytDubProvider = id) }
                    }
                }
            }

            StudioSliderRow(
                label = "Original audio while dubbing",
                valueText = if (settings.ytDubOriginalVolume <= 0.01f) "Muted (0%)" else "${(settings.ytDubOriginalVolume * 100).roundToInt()}%",
                value = settings.ytDubOriginalVolume,
                range = 0f..1f
            ) { v -> onUpdateSettings { it.copy(ytDubOriginalVolume = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0f to "0% Mute", 0.08f to "8% Soft", 0.18f to "18% Low").forEach { (vol, lbl) ->
                    StudioPill(lbl, kotlin.math.abs(settings.ytDubOriginalVolume - vol) < 0.015f) {
                        onUpdateSettings { it.copy(ytDubOriginalVolume = vol) }
                    }
                }
            }

            StudioToggleRow(
                title = "Match dub speed to caption timing",
                subtitle = "Speeds up voice slightly if translation runs longer than cue",
                checked = settings.ytDubSpeedMatch
            ) { on -> onUpdateSettings { it.copy(ytDubSpeedMatch = on) } }

            // Persistent batch pre-dubbing card
            Surface(color = YtColors.Bg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pre-dub entire video", color = YtColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "Saved clips: ${dubState.cachedClips} (persists when you close the app)",
                                color = YtColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        if (dubState.isBatchRunning) {
                            StudioPill("Stop", false, onClick = onCancelBatchDub)
                        } else {
                            StudioPill("Pre-dub", hasCues, onClick = onStartBatchDub)
                        }
                    }
                    if (dubState.isBatchRunning || dubState.batchProgress > 0f) {
                        LinearProgressIndicator(
                            progress = { dubState.batchProgress.coerceIn(0f, 1f) },
                            color = YtColors.Blue,
                            trackColor = YtColors.Pill,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                        val txt = if (dubState.batchTotal > 0) {
                            "${dubState.batchDone} / ${dubState.batchTotal} · ${(dubState.batchProgress * 100).roundToInt()}%"
                        } else {
                            "${dubState.cachedClips} clips ready on disk"
                        }
                        Text(txt, color = YtColors.TextSecondary, fontSize = 11.sp)
                    }
                    dubState.lastError?.let { err ->
                        Text(err, color = Color(0xFFFF8A8A), fontSize = 11.sp)
                    }
                    if (dubState.cachedClips > 0 && !dubState.isBatchRunning) {
                        Text(
                            "Clear this video's dub cache",
                            color = YtColors.TextSecondary,
                            fontSize = 11.5.sp,
                            modifier = Modifier.clickable(onClick = onClearCache)
                        )
                    }
                }
            }

            // Free NVIDIA MagpieTTS & live Nemotron NIM section
            HorizontalDivider(color = YtColors.Divider)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(LucideIcons.Key, null, tint = Color(0xFF76B900), modifier = Modifier.size(16.dp))
                Text("NVIDIA AI (Free Tier — build.nvidia.com)", color = YtColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Uses live Nemotron 3.5 Lightning (replaces retired Llama 3.3 70B) with automatic fallback & MagpieTTS Multilingual.",
                color = YtColors.TextSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YtColors.Bg, RoundedCornerShape(8.dp))
                    .border(1.dp, YtColors.Divider, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = settings.nvidiaApiKey,
                    onValueChange = { k -> onUpdateSettings { it.copy(nvidiaApiKey = k) } },
                    singleLine = true,
                    textStyle = TextStyle(color = YtColors.TextPrimary, fontSize = 12.5.sp),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    cursorBrush = SolidColor(YtColors.Blue),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (settings.nvidiaApiKey.isEmpty()) {
                            Text("Paste nvapi-...", color = YtColors.TextSecondary, fontSize = 12.5.sp)
                        }
                        inner()
                    }
                )
                Icon(
                    if (showKey) LucideIcons.EyeOff else LucideIcons.Eye,
                    contentDescription = "Show key",
                    tint = YtColors.TextSecondary,
                    modifier = Modifier.size(18.dp).clickable { showKey = !showKey }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioPill(
                    label = if (testingKey) "Testing…" else "Test key",
                    active = !testingKey && settings.nvidiaApiKey.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (testingKey || settings.nvidiaApiKey.isBlank()) return@StudioPill
                    testingKey = true
                    testResult = null
                    scope.launch {
                        NvidiaNimClient.testKey(settings.nvidiaApiKey, settings.nvidiaLlmModel)
                            .onSuccess { (workingModel, msg) ->
                                testResult = msg
                                if (workingModel != settings.nvidiaLlmModel) {
                                    onUpdateSettings { it.copy(nvidiaLlmModel = workingModel) }
                                }
                            }
                            .onFailure { err ->
                                testResult = "Error: ${err.message}"
                            }
                        testingKey = false
                    }
                }
                StudioPill(
                    label = if (loadingModels) "Loading…" else "Refresh models",
                    active = !loadingModels && settings.nvidiaApiKey.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (loadingModels || settings.nvidiaApiKey.isBlank()) return@StudioPill
                    loadingModels = true
                    scope.launch {
                        NvidiaNimClient.fetchLiveModels(settings.nvidiaApiKey)
                            .onSuccess { list ->
                                if (list.isNotEmpty()) {
                                    liveModels = list
                                    testResult = "Connected: loaded ${list.size} live models"
                                }
                            }
                            .onFailure { err -> testResult = "Error: ${err.message}" }
                        loadingModels = false
                    }
                }
                StudioPill(
                    label = "Test TTS",
                    active = settings.nvidiaApiKey.isNotBlank()
                ) {
                    if (settings.nvidiaApiKey.isNotBlank()) onTestNvidiaVoice()
                }
            }
            testResult?.let { msg ->
                Text(
                    msg,
                    color = if (msg.startsWith("Connected")) Color(0xFF86EFAC) else Color(0xFFFF8A8A),
                    fontSize = 11.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text("Live NVIDIA LLM model", color = YtColors.TextSecondary, fontSize = 12.sp)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                liveModels.take(12).forEach { id ->
                    val short = id.substringAfter('/')
                    StudioPill(short, settings.nvidiaLlmModel == id) {
                        onUpdateSettings { it.copy(nvidiaLlmModel = id) }
                    }
                }
            }
            Text("NVIDIA Magpie speaker (auto-matched to target language)", color = YtColors.TextSecondary, fontSize = 12.sp)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NvidiaNimClient.magpieVoices.forEach { (id, label) ->
                    val curShort = settings.nvidiaTtsVoice.substringAfterLast('.')
                    StudioPill(label, curShort.equals(id, true)) {
                        onUpdateSettings { it.copy(nvidiaTtsVoice = id) }
                    }
                }
            }

            // Offline Neural Voice Packs (Sherpa-ONNX v1.13.8 w/ working espeak-ng + Supertonic-3)
            HorizontalDivider(color = YtColors.Divider)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(LucideIcons.CloudDownload, null, tint = YtColors.Blue, modifier = Modifier.size(16.dp))
                Text("Offline Neural Voices (No API key · v1.13.8)", color = YtColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
            StudioSliderRow(
                label = "Speaker ID (multi-voice packs)",
                valueText = "#${settings.ytSelectedSpeakerId}",
                value = settings.ytSelectedSpeakerId.toFloat(),
                range = 0f..9f,
                steps = 8
            ) { v -> onUpdateSettings { it.copy(ytSelectedSpeakerId = v.roundToInt()) } }

            VoicePackManager.catalog.forEach { spec ->
                VoicePackRow(
                    spec = spec,
                    installed = spec.id in installedPackIds,
                    selected = settings.ytSelectedVoicePackId == spec.id,
                    dl = downloads[spec.id],
                    onSelect = { onUpdateSettings { it.copy(ytSelectedVoicePackId = spec.id) } },
                    onDownload = { onDownloadPack(spec) },
                    onCancel = { onCancelDownload(spec.id) },
                    onDelete = { onDeletePack(spec.id) },
                    onTest = { onTestVoicePack(spec) }
                )
            }
        }
    }
}

@Composable
private fun VoicePackRow(
    spec: VoicePackSpec,
    installed: Boolean,
    selected: Boolean,
    dl: VoiceDownloadState?,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit
) {
    Surface(
        color = if (selected && installed) Color(0xFF172536) else YtColors.Bg,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (selected && installed) Modifier.border(1.dp, YtColors.Blue.copy(alpha = 0.7f), RoundedCornerShape(10.dp)) else Modifier)
            .clickable(enabled = installed, onClick = onSelect)
    ) {
        Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(spec.name, color = YtColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (spec.recommended) {
                            Text("BEST", color = YtColors.Blue, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("${spec.subtitle} · ${spec.voicesCount}v · ${spec.sizeMb} MB", color = YtColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${spec.languages} · ${spec.license}", color = YtColors.TextSecondary.copy(alpha = 0.8f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                when {
                    dl?.isDownloading == true || dl?.isExtracting == true -> {
                        StudioPill("Cancel", false, onClick = onCancel)
                    }
                    installed -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioPill("Test", selected, onClick = onTest)
                            Icon(LucideIcons.Trash2, "Delete", tint = YtColors.TextSecondary, modifier = Modifier.size(17.dp).clickable(onClick = onDelete))
                        }
                    }
                    else -> {
                        StudioPill(if (!dl?.error.isNullOrBlank()) "Retry" else "Download", true, onClick = onDownload)
                    }
                }
            }
            if (dl != null) {
                if (dl.isDownloading || dl.isExtracting) {
                    LinearProgressIndicator(
                        progress = { dl.progress.coerceIn(0f, 1f) },
                        color = YtColors.Blue,
                        trackColor = YtColors.Pill,
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                    )
                    val info = if (dl.isExtracting) {
                        "Extracting & verifying neural model…"
                    } else {
                        val gotMb = dl.bytesDownloaded / 1_048_576f
                        val totMb = (dl.totalBytes.coerceAtLeast(1L)) / 1_048_576f
                        String.format(Locale.US, "%.1f / %.1f MB (%.0f%%) · %.1f MB/s", gotMb, totMb, dl.progress * 100f, dl.speedMbps)
                    }
                    Text(info, color = YtColors.Blue, fontSize = 10.5.sp)
                } else if (!dl.error.isNullOrBlank()) {
                    Text(dl.error, color = Color(0xFFFF8A8A), fontSize = 10.5.sp)
                }
            }
        }
    }
}

/**
 * Smart AI Lecture Cutter + FFmpeg 8.1.9 LTS Export Studio Sheet.
 */
@Composable
internal fun YtLectureCutSheetContent(
    settings: AppSettings,
    segments: List<CutSegment>,
    totalDurationMs: Long,
    analyzing: Boolean,
    analyzeStatus: String,
    ffmpegState: FfmpegJobState,
    hasCues: Boolean,
    hasDubClips: Boolean,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRunLocalAnalyze: () -> Unit,
    onRunNvidiaAnalyze: () -> Unit,
    onToggleSegmentCut: (String) -> Unit,
    onJumpToSegment: (Long) -> Unit,
    onClearSegments: () -> Unit,
    onExportCleanMp4: () -> Unit,
    onExportDubM4a: () -> Unit,
    onExtractWav: () -> Unit,
    onCancelFfmpeg: () -> Unit,
    onShareFile: (File) -> Unit,
    onClose: () -> Unit
) {
    val activeCuts = segments.filter { it.isCut }
    val savedMs = activeCuts.sumOf { it.durationMs }
    val lectureMs = (totalDurationMs - savedMs).coerceAtLeast(0L)
    val savedPct = if (totalDurationMs > 0L) ((savedMs * 100f) / totalDurationMs).roundToInt() else 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 620.dp)
            .background(YtColors.Surface)
            .verticalScroll(rememberScrollState())
            .padding(top = 14.dp, bottom = 28.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(LucideIcons.Scissors, null, tint = YtColors.Blue, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Lecture Cutter & FFmpeg Studio", color = YtColors.TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(LucideIcons.X, null, tint = YtColors.TextSecondary, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = YtColors.Divider)

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StudioToggleRow(
                title = "Auto-skip non-lecture (BLUE) parts",
                subtitle = "When you seek back/land inside blue, you finish it before skipping resumes",
                checked = settings.ytCutEnabled
            ) { on -> onUpdateSettings { it.copy(ytCutEnabled = on) } }

            StudioToggleRow(
                title = "Show BLUE segments on timeline",
                subtitle = "Highlights non-lecture parts in blue along the seekbar",
                checked = settings.ytShowBlueSegments
            ) { on -> onUpdateSettings { it.copy(ytShowBlueSegments = on) } }

            StudioToggleRow(
                title = "Combine free SponsorBlock segments",
                subtitle = "Adds community sponsor/intro/outro/filler blocks (YouTube)",
                checked = settings.ytUseSponsorBlock
            ) { on -> onUpdateSettings { it.copy(ytUseSponsorBlock = on) } }

            StudioSliderRow(
                label = "Cut sensitivity",
                valueText = when {
                    settings.ytCutSensitivity >= 0.72f -> "Aggressive"
                    settings.ytCutSensitivity <= 0.35f -> "Conservative"
                    else -> "Balanced"
                },
                value = settings.ytCutSensitivity,
                range = 0.2f..0.9f
            ) { v -> onUpdateSettings { it.copy(ytCutSensitivity = v) } }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YtColors.Bg, RoundedCornerShape(8.dp))
                    .border(1.dp, YtColors.Divider, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(LucideIcons.Bot, null, tint = Color(0xFF76B900), modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = settings.nvidiaLlmModel,
                    onValueChange = { m -> onUpdateSettings { it.copy(nvidiaLlmModel = m) } },
                    singleLine = true,
                    textStyle = TextStyle(color = YtColors.TextPrimary, fontSize = 12.sp),
                    cursorBrush = SolidColor(YtColors.Blue),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioPill(
                    label = if (analyzing) "Scanning…" else "On-Device + SponsorBlock",
                    active = !analyzing,
                    onClick = onRunLocalAnalyze,
                    modifier = Modifier.weight(1f)
                )
                StudioPill(
                    label = "NVIDIA AI Scan",
                    active = !analyzing && settings.nvidiaApiKey.isNotBlank() && hasCues,
                    onClick = onRunNvidiaAnalyze,
                    modifier = Modifier.weight(1f)
                )
            }

            if (analyzing || analyzeStatus.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (analyzing) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = YtColors.Blue)
                    Text(analyzeStatus, color = YtColors.TextSecondary, fontSize = 11.5.sp)
                }
            }

            if (segments.isNotEmpty()) {
                Surface(color = Color(0xFF132234), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${activeCuts.size} cut (BLUE) · ${segments.size - activeCuts.size} kept",
                                color = YtColors.Blue,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (totalDurationMs > 0L) {
                                Text(
                                    "Lecture: ${NewPipeYouTubeEngine.formatDuration(lectureMs / 1000L)} (saved ${NewPipeYouTubeEngine.formatDuration(savedMs / 1000L)} · $savedPct%)",
                                    color = YtColors.TextPrimary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        Text("Clear", color = YtColors.TextSecondary, fontSize = 11.5.sp, modifier = Modifier.clickable(onClick = onClearSegments).padding(6.dp))
                    }
                }

                segments.forEach { seg ->
                    Surface(
                        color = if (seg.isCut) Color(0xFF162436) else YtColors.Bg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (seg.isCut) YtColors.Blue.copy(alpha = 0.65f) else YtColors.Divider,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onJumpToSegment(seg.startMs + 80L) }
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "${NewPipeYouTubeEngine.formatDuration(seg.startMs / 1000L)} → ${NewPipeYouTubeEngine.formatDuration(seg.endMs / 1000L)}",
                                        color = if (seg.isCut) YtColors.Blue else YtColors.TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(seg.source, color = YtColors.TextSecondary, fontSize = 10.sp)
                                }
                                Text(seg.label, color = YtColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                Text(seg.reason, color = YtColors.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            StudioPill(
                                label = if (seg.isCut) "Cut" else "Keep",
                                active = seg.isCut,
                                onClick = { onToggleSegmentCut(seg.id) }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = YtColors.Divider)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(LucideIcons.Clapperboard, null, tint = YtColors.TextPrimary, modifier = Modifier.size(16.dp))
                Text("FFmpeg 8.1 Studio Export", color = YtColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Runs natively on arm64-v8a with FFmpeg 8.1.9 LTS GPL (lossless -c copy + libx264/MediaCodec fallback). Works on local files & direct streams.",
                color = YtColors.TextSecondary,
                fontSize = 11.sp
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioPill("Cut Lecture MP4", !ffmpegState.isRunning && activeCuts.isNotEmpty(), Modifier.weight(1f), onExportCleanMp4)
                    StudioPill("AI Dub M4A", !ffmpegState.isRunning && hasDubClips, Modifier.weight(1f), onExportDubM4a)
                }
                StudioPill("Extract 16 kHz WAV", !ffmpegState.isRunning, Modifier.fillMaxWidth(), onExtractWav)
            }

            if (ffmpegState.isRunning || ffmpegState.outputFile != null || ffmpegState.error != null) {
                Surface(color = YtColors.Bg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                ffmpegState.title.ifBlank { if (ffmpegState.error != null) "FFmpeg status" else "Idle" },
                                color = YtColors.TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            if (ffmpegState.isRunning) {
                                Text("Cancel", color = Color(0xFFFF8A8A), fontSize = 11.5.sp, modifier = Modifier.clickable(onClick = onCancelFfmpeg))
                            }
                        }
                        if (ffmpegState.isRunning) {
                            LinearProgressIndicator(
                                progress = { ffmpegState.progress.coerceIn(0f, 1f) },
                                color = YtColors.Blue,
                                trackColor = YtColors.Pill,
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                            )
                            Text(
                                "${(ffmpegState.progress * 100).roundToInt()}% · ${NewPipeYouTubeEngine.formatDuration(ffmpegState.timecodeMs / 1000L)}",
                                color = YtColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        ffmpegState.outputFile?.let { file ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "${file.name} (${String.format(Locale.US, "%.1f", file.length() / 1_048_576f)} MB)",
                                    color = Color(0xFF86EFAC),
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                StudioPill("Share", true) { onShareFile(file) }
                            }
                        }
                        ffmpegState.error?.let { err ->
                            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(err, color = Color(0xFFFF8A8A), fontSize = 11.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Copy FFmpeg log",
                                    color = YtColors.Blue,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.clickable {
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(ffmpegState.fullErrorLog.ifBlank { err }))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = YtColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = YtColors.TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0F0F0F),
                checkedTrackColor = YtColors.Blue,
                uncheckedThumbColor = YtColors.TextSecondary,
                uncheckedTrackColor = YtColors.Pill
            )
        )
    }
}

@Composable
private fun StudioSliderRow(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = YtColors.TextPrimary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            Text(valueText, color = YtColors.Blue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(thumbColor = YtColors.Blue, activeTrackColor = YtColors.Blue, inactiveTrackColor = YtColors.Pill),
            modifier = Modifier.height(26.dp)
        )
    }
}

@Composable
private fun StudioPill(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) YtColors.PillActive else YtColors.Pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) Color(0xFF0F0F0F) else YtColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
