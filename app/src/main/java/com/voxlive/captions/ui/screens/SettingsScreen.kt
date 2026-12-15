package com.voxlive.captions.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxlive.captions.BuildConfig
import com.voxlive.captions.data.model.DisplayMode
import com.voxlive.captions.data.model.SpeechEngineMode
import com.voxlive.captions.data.model.ThemeStyle
import com.voxlive.captions.data.model.TranslationMode
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.VoxColors

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onOpenOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsState()
    var glossaryFind by remember { mutableStateOf("") }
    var glossaryReplace by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Studio Settings", style = MaterialTheme.typography.headlineLarge)

        // Live Caption Preview Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface.copy(alpha = settings.captionBgOpacity),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("LIVE STYLE PREVIEW", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))
                if (settings.displayMode != DisplayMode.TRANSLATED_ONLY) {
                    Text(
                        "Fast offline live captions work everywhere.",
                        fontSize = (settings.captionFontSizeSp - 4f).coerceAtLeast(12f).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (settings.displayMode != DisplayMode.ORIGINAL_ONLY) {
                    Text(
                        "Los subtítulos rápidos funcionan sin conexión.",
                        fontSize = settings.captionFontSizeSp.sp,
                        fontWeight = if (settings.captionBold) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Theme & Display
        SettingsSection("Appearance & Readability") {
            Text("Theme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ThemeStyle.entries.forEach { t ->
                    FilterChip(
                        selected = settings.themeStyle == t,
                        onClick = { viewModel.setThemeStyle(t) },
                        label = { Text(t.label) }
                    )
                }
            }
            SliderRow(
                label = "Caption Size",
                valueLabel = "${settings.captionFontSizeSp.toInt()} sp",
                value = settings.captionFontSizeSp,
                range = 13f..38f,
                onChange = { v -> viewModel.updateSettings { it.copy(captionFontSizeSp = v) } }
            )
            SliderRow(
                label = "Card Opacity",
                valueLabel = "${(settings.captionBgOpacity * 100).toInt()}%",
                value = settings.captionBgOpacity,
                range = 0.45f..1.0f,
                onChange = { v -> viewModel.updateSettings { it.copy(captionBgOpacity = v) } }
            )
            SwitchRow("Bold Captions", "High contrast for noisy or bright rooms", settings.captionBold) {
                viewModel.updateSettings { s -> s.copy(captionBold = it) }
            }
            SwitchRow("Show Timestamps", "HH:mm:ss clock on every caption", settings.showTimestamps) {
                viewModel.updateSettings { s -> s.copy(showTimestamps = it) }
            }
            SwitchRow("Show Latency Badge", "Display live ms & translation engine", settings.showLatencyBadge) {
                viewModel.updateSettings { s -> s.copy(showLatencyBadge = it) }
            }
            SwitchRow("Sound Event Tags", "Show [Music/Tone], [Loud], [Silence]", settings.showSoundTags) {
                viewModel.updateSettings { s -> s.copy(showSoundTags = it) }
            }
            SwitchRow("Speaker Labels", "Manual S1–S4 turn chip on Live screen", settings.showSpeakerLabels) {
                viewModel.updateSettings { s -> s.copy(showSpeakerLabels = it) }
            }
            SwitchRow("Keep Screen On", "Prevent dim/lock while captioning", settings.keepScreenOn) {
                viewModel.updateSettings { s -> s.copy(keepScreenOn = it) }
            }
            SwitchRow("Auto-Scroll Live Feed", "Follow newest words smoothly", settings.autoScroll) {
                viewModel.updateSettings { s -> s.copy(autoScroll = it) }
            }
        }

        // Speech Recognition
        SettingsSection("Speech Engine") {
            SpeechEngineMode.entries.forEach { mode ->
                SelectableOptionRow(
                    title = mode.label,
                    subtitle = mode.subtitle,
                    selected = settings.speechEngine == mode,
                    onClick = { viewModel.setSpeechEngine(mode) }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow("Mute Start/Stop Beep", "Silence Android recognizer chime (Mic mode)", settings.muteBeepSound) {
                viewModel.updateSettings { s -> s.copy(muteBeepSound = it) }
            }
            SwitchRow("Continuous Auto-Restart", "Seamless captions across pauses", settings.autoRestart) {
                viewModel.updateSettings { s -> s.copy(autoRestart = it) }
            }
            SwitchRow("Smart Punctuation", "Auto-capitalize & add periods / ?", settings.smartPunctuation) {
                viewModel.updateSettings { s -> s.copy(smartPunctuation = it) }
            }
            SwitchRow("Profanity Filter", "Mask explicit words in captions", settings.profanityFilter) {
                viewModel.updateSettings { s -> s.copy(profanityFilter = it) }
            }
            SliderRow(
                label = "Voice Activity Threshold",
                valueLabel = "${settings.vadThresholdDb.toInt()} dB",
                value = settings.vadThresholdDb,
                range = -56f..-24f,
                onChange = { v -> viewModel.updateSettings { it.copy(vadThresholdDb = v) } }
            )
        }

        // Translation Pipeline
        SettingsSection("Translation Engine") {
            TranslationMode.entries.forEach { mode ->
                SelectableOptionRow(
                    title = mode.label,
                    subtitle = mode.subtitle,
                    selected = settings.translationMode == mode,
                    onClick = { viewModel.setTranslationMode(mode) }
                )
            }
            SliderRow(
                label = "Live Partial Debounce",
                valueLabel = "${settings.partialTranslateDebounceMs} ms",
                value = settings.partialTranslateDebounceMs.toFloat(),
                range = 60f..500f,
                onChange = { v -> viewModel.updateSettings { it.copy(partialTranslateDebounceMs = v.toLong()) } }
            )
            OutlinedTextField(
                value = settings.customLibreTranslateUrl,
                onValueChange = { url -> viewModel.updateSettings { it.copy(customLibreTranslateUrl = url) } },
                label = { Text("Custom LibreTranslate HTTPS URL (optional)") },
                placeholder = { Text("https://libretranslate.example.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = settings.customLibreTranslateApiKey,
                onValueChange = { key -> viewModel.updateSettings { it.copy(customLibreTranslateApiKey = key) } },
                label = { Text("LibreTranslate API Key (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(onClick = viewModel::clearTranslationCache, modifier = Modifier.fillMaxWidth()) {
                Text("Clear Instant Translation Cache")
            }
        }

        // Floating Overlay
        SettingsSection("Floating Overlay") {
            SliderRow(
                label = "Overlay Font Size",
                valueLabel = "${settings.overlayFontSizeSp.toInt()} sp",
                value = settings.overlayFontSizeSp,
                range = 12f..30f,
                onChange = { v -> viewModel.updateSettings { it.copy(overlayFontSizeSp = v) } }
            )
            SliderRow(
                label = "Overlay Opacity",
                valueLabel = "${(settings.overlayOpacity * 100).toInt()}%",
                value = settings.overlayOpacity,
                range = 0.30f..1.0f,
                onChange = { v -> viewModel.updateSettings { it.copy(overlayOpacity = v) } }
            )
            SliderRow(
                label = "Overlay Width",
                valueLabel = "${settings.overlayWidthPercent}%",
                value = settings.overlayWidthPercent.toFloat(),
                range = 55f..100f,
                onChange = { v -> viewModel.updateSettings { it.copy(overlayWidthPercent = v.toInt()) } }
            )
            SwitchRow("Show Original Line", "Display bilingual source above translation", settings.overlayShowOriginal) {
                viewModel.updateSettings { s -> s.copy(overlayShowOriginal = it) }
            }
            SwitchRow("Click-Through Lock", "Pass touches directly to apps underneath", settings.overlayLocked) {
                viewModel.updateSettings { s -> s.copy(overlayLocked = it) }
            }
            SwitchRow("Auto-Open Overlay", "Show floating bar whenever Live starts", settings.overlayAutoLaunch) {
                viewModel.updateSettings { s -> s.copy(overlayAutoLaunch = it) }
            }
            SwitchRow("Cinema Subtitle Mode", "Auto-hide buttons while watching YouTube (tap bar to show)", settings.overlayCinemaMode) {
                viewModel.updateSettings { s -> s.copy(overlayCinemaMode = it) }
            }
            SwitchRow("Bottom Subtitle Position", "Anchor overlay at bottom like YouTube CC (still draggable)", settings.overlayBottomAnchor) {
                viewModel.updateSettings { s -> s.copy(overlayBottomAnchor = it) }
            }
            OutlinedButton(onClick = onOpenOverlayPermission, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.PictureInPictureAlt, null, Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Manage 'Display Over Other Apps' Permission")
            }
        }

        // Text-to-Speech
        SettingsSection("Voice Read-Aloud (TTS)") {
            SwitchRow("Auto-Speak Live Mode", "Read every finalized translation aloud", settings.ttsAutoSpeakLive) {
                viewModel.updateSettings { s -> s.copy(ttsAutoSpeakLive = it) }
            }
            SwitchRow("Auto-Speak Face-to-Face", "Speak replies aloud in Conversation mode", settings.ttsAutoSpeakConverse) {
                viewModel.updateSettings { s -> s.copy(ttsAutoSpeakConverse = it) }
            }
            SliderRow(
                label = "Speech Rate",
                valueLabel = String.format("%.1fx", settings.ttsSpeechRate),
                value = settings.ttsSpeechRate,
                range = 0.6f..1.8f,
                onChange = { v -> viewModel.updateSettings { it.copy(ttsSpeechRate = v) } }
            )
            SliderRow(
                label = "Voice Pitch",
                valueLabel = String.format("%.1f", settings.ttsPitch),
                value = settings.ttsPitch,
                range = 0.6f..1.5f,
                onChange = { v -> viewModel.updateSettings { it.copy(ttsPitch = v) } }
            )
            OutlinedButton(
                onClick = { viewModel.speak("VoxLive voice interpreter is ready.", "en") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.VolumeUp, null, Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Test Voice Output")
            }
        }

        // Custom Glossary
        SettingsSection("Custom Glossary & Corrections") {
            Text(
                "Fix names, jargon, or recurring mishearings before translation.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = glossaryFind,
                    onValueChange = { glossaryFind = it },
                    label = { Text("Heard") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = glossaryReplace,
                    onValueChange = { glossaryReplace = it },
                    label = { Text("Replace with") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    viewModel.addGlossaryEntry(glossaryFind, glossaryReplace)
                    glossaryFind = ""
                    glossaryReplace = ""
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add", tint = MaterialTheme.colorScheme.primary)
                }
            }
            settings.glossary.forEach { entry ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${entry.find}  →  ${entry.replace}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.removeGlossaryEntry(entry.find) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Storage & About
        SettingsSection("History & About") {
            SwitchRow("Auto-Save Sessions", "Keep transcripts on device for SRT/VTT export", settings.autoSaveSessions) {
                viewModel.updateSettings { s -> s.copy(autoSaveSessions = it) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                "VoxLive v${BuildConfig.VERSION_NAME} — 100% Free & Ad-Free",
                style = MaterialTheme.typography.titleMedium,
                color = VoxColors.Cyan
            )
            Text(
                "Powered by on-device Google ML Kit (59 offline translation languages + bundled Language ID), Apache-2.0 Vosk offline PCM speech recognition, Android SpeechRecognizer, and TextToSpeech. Add the VoxLive tile to Android Quick Settings to start captions from anywhere.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(valueLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun SelectableOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(12.dp),
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
