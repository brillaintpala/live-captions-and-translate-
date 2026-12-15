package com.voxlive.captions.ui.components

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.VoxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeModeSheet(
    viewModel: MainViewModel,
    onOpenOverlayPermission: () -> Unit,
    onStartYouTubeMode: (AudioSourceMode, openYouTubeApp: Boolean) -> Unit,
    onOpenDirectPlayer: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val voskInstalled by viewModel.voskInstalledIds.collectAsState()
    val voskDownloads by viewModel.voskDownloads.collectAsState()
    val mlKitDownloaded by viewModel.mlKitDownloaded.collectAsState()
    val mlKitBusy by viewModel.mlKitBusy.collectAsState()

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedMode by remember { mutableStateOf(AudioSourceMode.INTERNAL_AUDIO) }

    var canOverlay by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Match the video's spoken language to the best Vosk offline model (default to English US for Auto)
    val recommendedVosk = remember(settings.sourceLang) {
        if (settings.sourceLang == LanguageCatalog.AUTO_DETECT_CODE) {
            LanguageCatalog.findVoskModelForLang("en")
        } else {
            LanguageCatalog.findVoskModelForLang(settings.sourceLang)
        }
    }
    val hasAnyVosk = voskInstalled.isNotEmpty()
    val voskReady = recommendedVosk?.let { voskInstalled.contains(it.id) } ?: hasAnyVosk
    val voskDl = recommendedVosk?.let { voskDownloads[it.id] }

    val targetInfo = remember(settings.targetLang) { LanguageCatalog.findByCode(settings.targetLang) }
    val targetBase = LanguageCatalog.baseLangCode(settings.targetLang)
    val mlKitReady = !targetInfo.mlKitSupported || mlKitDownloaded.contains(targetBase)
    val mlKitLoading = mlKitBusy.contains(targetBase)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Color(0xFFFF0033).copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFFFF2B55),
                        modifier = Modifier
                            .padding(8.dp)
                            .size(22.dp)
                    )
                }
                Column {
                    Text("YouTube Live Translate", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${LanguageCatalog.findByCode(settings.sourceLang).name} → ${targetInfo.name} · Floating Cinema Subtitles",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // RECOMMENDED NO-SCREEN-CAPTURE TUNNEL (NewPipeExtractor)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = VoxColors.Emerald.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, VoxColors.Emerald.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "RECOMMENDED · NO SCREEN CAPTURE NEEDED",
                        style = MaterialTheme.typography.labelSmall,
                        color = VoxColors.Emerald,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Built-in Direct YouTube Tunnel (NewPipeExtractor) — paste a link or tap Share → VoxLive in YouTube. Works on every Android phone with synced bilingual subtitles & SRT export.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenDirectPlayer()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VoxColors.Emerald,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Direct YouTube Player (Paste / Share Link)", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Text(
                "Or float subtitles over the YouTube app:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Audio source selector
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedMode == AudioSourceMode.INTERNAL_AUDIO,
                    onClick = { selectedMode = AudioSourceMode.INTERNAL_AUDIO },
                    leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, Modifier.size(16.dp)) },
                    label = { Text("Phone Audio (Best)") }
                )
                FilterChip(
                    selected = selectedMode == AudioSourceMode.MICROPHONE,
                    onClick = { selectedMode = AudioSourceMode.MICROPHONE },
                    leadingIcon = { Icon(Icons.Rounded.Mic, null, Modifier.size(16.dp)) },
                    label = { Text("Speaker / TV Mic") }
                )
            }

            Text(
                text = if (selectedMode == AudioSourceMode.INTERNAL_AUDIO)
                    "Captures YouTube's audio directly inside your phone — works even with headphones/earbuds and ignores room noise."
                else
                    "Uses your mic to translate YouTube playing on a TV, laptop, or external speaker while floating subtitles on screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Step 1: Floating overlay permission
            SetupStepCard(
                step = "1. Floating Overlay",
                detail = if (canOverlay) "Ready to float subtitles over YouTube" else "Allow 'Display over other apps'",
                done = canOverlay,
                actionLabel = if (canOverlay) null else "Allow",
                onAction = onOpenOverlayPermission
            )

            // Step 2: Offline audio engine for direct internal YouTube audio
            if (selectedMode == AudioSourceMode.INTERNAL_AUDIO) {
                val label = recommendedVosk?.let { "${it.displayName} (${it.sizeMb} MB)" }
                    ?: "Offline audio pack"
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (voskReady) VoxColors.Emerald.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (voskReady) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (voskReady) VoxColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("2. Offline Audio Pack", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (voskReady) "Installed · Zero-beep continuous YouTube captions"
                                    else if (recommendedVosk != null) "Recommended: $label — Apache 2.0, 100% free"
                                    else "Install any pack in Offline tab (or Android 13+ OS pipe)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!voskReady && recommendedVosk != null && voskDl == null) {
                                TextButton(onClick = { viewModel.downloadVoskModel(recommendedVosk) }) {
                                    Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Get")
                                }
                            }
                        }
                        if (voskDl != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            if (voskDl.isExtracting) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text("Extracting…", style = MaterialTheme.typography.labelSmall, color = VoxColors.Cyan)
                            } else if (voskDl.isDownloading) {
                                LinearProgressIndicator(
                                    progress = { voskDl.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    "${(voskDl.progress * 100).toInt()}% downloaded",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (!voskDl.error.isNullOrBlank()) {
                                Text(voskDl.error, style = MaterialTheme.typography.labelSmall, color = VoxColors.Crimson)
                            }
                        }
                    }
                }
            }

            // Step 3: Translation pack status
            SetupStepCard(
                step = if (selectedMode == AudioSourceMode.INTERNAL_AUDIO) "3. Target Translation" else "2. Target Translation",
                detail = when {
                    !targetInfo.mlKitSupported -> "${targetInfo.name} uses live online hybrid translation automatically"
                    mlKitReady -> "${targetInfo.name} offline ML Kit pack ready (~25ms)"
                    else -> "Optional ~30 MB offline pack for fastest ${targetInfo.name} translation"
                },
                done = mlKitReady,
                loading = mlKitLoading,
                actionLabel = if (!mlKitReady && targetInfo.mlKitSupported) "Get" else null,
                onAction = { viewModel.downloadMlKitModel(targetBase) }
            )

            // Cinema Mode toggle
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Subtitles, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cinema Subtitles", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Bottom-anchored, auto-resizes in landscape fullscreen, tap bar to show controls",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.overlayCinemaMode,
                        onCheckedChange = { enabled ->
                            viewModel.updateSettings {
                                it.copy(overlayCinemaMode = enabled, overlayBottomAnchor = true)
                            }
                        }
                    )
                }
            }

            // Primary Launch Buttons
            Button(
                onClick = {
                    onDismiss()
                    onStartYouTubeMode(selectedMode, true)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFF0033),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Start Live Translate & Open YouTube", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onStartYouTubeMode(selectedMode, false)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Start Floating Subtitles Only (Any Video App)")
            }
        }
    }
}

@Composable
private fun SetupStepCard(
    step: String,
    detail: String,
    done: Boolean,
    loading: Boolean = false,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (done) VoxColors.Emerald.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (done) VoxColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(step, style = MaterialTheme.typography.titleMedium)
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                loading -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                actionLabel != null -> TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}
