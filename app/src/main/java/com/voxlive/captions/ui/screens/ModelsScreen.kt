package com.voxlive.captions.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxlive.captions.VoxLiveApp
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.data.model.LanguageInfo
import com.voxlive.captions.data.model.VoskDownloadState
import com.voxlive.captions.data.model.VoskModelSpec
import com.voxlive.captions.engine.ai.VoiceDownloadState
import com.voxlive.captions.engine.ai.VoicePackManager
import com.voxlive.captions.engine.ai.VoicePackSpec
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.LucideIcons
import com.voxlive.captions.ui.theme.VoxColors
import java.util.Locale

@Composable
fun ModelsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val app = remember { context.applicationContext as VoxLiveApp }
    val settings by viewModel.settings.collectAsState()
    val mlKitDownloaded by viewModel.mlKitDownloaded.collectAsState()
    val mlKitBusy by viewModel.mlKitBusy.collectAsState()
    val voskInstalled by viewModel.voskInstalledIds.collectAsState()
    val voskDownloads by viewModel.voskDownloads.collectAsState()
    val voiceInstalled by app.voicePackManager.installedIds.collectAsState()
    val voiceDownloads by app.voicePackManager.downloads.collectAsState()

    var tabIndex by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var testingPackId by remember { mutableStateOf<String?>(null) }

    val voskMb = remember(voskInstalled) { viewModel.totalVoskStorageMb() }
    val voiceMb = remember(voiceInstalled) { app.voicePackManager.totalInstalledMb() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp)
    ) {
        Column(modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)) {
            Text("Offline Packs", style = MaterialTheme.typography.headlineLarge)
            Text(
                text = "${mlKitDownloaded.size} translate · ${voskInstalled.size} Vosk ($voskMb MB) · ${voiceInstalled.size} AI voices ($voiceMb MB)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        TabRow(
            selectedTabIndex = tabIndex,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                text = { Text("Translate", fontSize = 12.sp, maxLines = 1) }
            )
            Tab(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                text = { Text("Speech", fontSize = 12.sp, maxLines = 1) }
            )
            Tab(
                selected = tabIndex == 2,
                onClick = { tabIndex = 2 },
                text = { Text("AI Voices", fontSize = 12.sp, maxLines = 1) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (tabIndex == 2) "Filter AI voice packs…" else "Filter languages…") },
            leadingIcon = { Icon(LucideIcons.Search, null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        when (tabIndex) {
            0 -> {
                val filteredMl = remember(query, mlKitDownloaded) {
                    val q = query.trim().lowercase()
                    LanguageCatalog.mlKitLanguages
                        .filter {
                            q.isEmpty() || it.name.lowercase().contains(q) ||
                                it.nativeName.lowercase().contains(q) || it.code.contains(q)
                        }
                        .sortedByDescending { mlKitDownloaded.contains(it.code) }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(LucideIcons.Zap, null, tint = VoxColors.Emerald, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "ML Kit neural packs (~30 MB each) translate offline in ~25ms with zero API keys.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp)
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredMl, key = { it.code }) { lang ->
                        MlKitPackRow(
                            lang = lang,
                            isDownloaded = mlKitDownloaded.contains(lang.code),
                            isBusy = mlKitBusy.contains(lang.code),
                            onDownload = { viewModel.downloadMlKitModel(lang.code) },
                            onDelete = { viewModel.deleteMlKitModel(lang.code) }
                        )
                    }
                }
            }

            1 -> {
                val filteredVosk = remember(query, voskInstalled) {
                    val q = query.trim().lowercase()
                    LanguageCatalog.voskModels
                        .filter {
                            q.isEmpty() || it.displayName.lowercase().contains(q) ||
                                it.nativeName.lowercase().contains(q) || it.langCode.lowercase().contains(q)
                        }
                        .sortedByDescending { voskInstalled.contains(it.id) }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(LucideIcons.AudioLines, null, tint = VoxColors.Cyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Vosk packs enable zero-beep offline mic AND direct player audio captions (no screen capture).",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp)
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredVosk, key = { it.id }) { spec ->
                        VoskPackRow(
                            spec = spec,
                            isInstalled = voskInstalled.contains(spec.id),
                            downloadState = voskDownloads[spec.id],
                            onDownload = { viewModel.downloadVoskModel(spec) },
                            onCancel = { viewModel.cancelVoskDownload(spec.id) },
                            onDelete = { viewModel.deleteVoskModel(spec) }
                        )
                    }
                }
            }

            else -> {
                val filteredVoices = remember(query, voiceInstalled) {
                    val q = query.trim().lowercase()
                    VoicePackManager.catalog
                        .filter {
                            q.isEmpty() || it.name.lowercase().contains(q) ||
                                it.subtitle.lowercase().contains(q) || it.languages.lowercase().contains(q)
                        }
                        .sortedByDescending { voiceInstalled.contains(it.id) }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(LucideIcons.Sparkles, null, tint = YtColors.Blue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Powered by sherpa-onnx v1.13.8 (full espeak-ng + Supertonic-3). Downloads keep running if you switch tabs. Tap Test to verify any pack.",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp)
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredVoices, key = { it.id }) { spec ->
                        ModelsVoicePackRow(
                            spec = spec,
                            isInstalled = voiceInstalled.contains(spec.id),
                            isSelected = settings.ytSelectedVoicePackId == spec.id,
                            isTesting = testingPackId == spec.id,
                            dl = voiceDownloads[spec.id],
                            onSelect = {
                                viewModel.updateSettings { it.copy(ytSelectedVoicePackId = spec.id) }
                                viewModel.notify("Active offline voice: ${spec.name}")
                            },
                            onDownload = {
                                app.voicePackManager.startDownload(spec) { res ->
                                    res.onSuccess {
                                        viewModel.updateSettings { it.copy(ytSelectedVoicePackId = spec.id) }
                                        viewModel.notify("Installed ${spec.name}")
                                    }.onFailure { err ->
                                        viewModel.notify(err.message ?: "Download failed")
                                    }
                                }
                            },
                            onCancel = { app.voicePackManager.cancel(spec.id) },
                            onDelete = {
                                app.voicePackManager.delete(spec.id)
                                viewModel.notify("Deleted ${spec.name}")
                            },
                            onTest = {
                                testingPackId = spec.id
                                app.aiDubController.previewVoice(
                                    packSpec = spec,
                                    nvidiaApiKey = null,
                                    nvidiaVoice = "",
                                    targetLang = settings.targetLang,
                                    speakerId = settings.ytSelectedSpeakerId
                                ) { res ->
                                    testingPackId = null
                                    res.onSuccess { viewModel.notify(it) }
                                        .onFailure { err -> viewModel.notify("Voice error: ${err.message}") }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MlKitPackRow(
    lang: LanguageInfo,
    isDownloaded: Boolean,
    isBusy: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp,
            if (isDownloaded) VoxColors.Emerald.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(lang.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${lang.nativeName} · ${lang.code.uppercase()} · ~30 MB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when {
                isBusy -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                isDownloaded -> {
                    Icon(LucideIcons.CheckCircle, null, tint = VoxColors.Emerald, modifier = Modifier.size(18.dp))
                    IconButton(onClick = onDelete) {
                        Icon(LucideIcons.Trash2, contentDescription = "Delete", tint = VoxColors.Crimson, modifier = Modifier.size(18.dp))
                    }
                }
                else -> {
                    TextButton(onClick = onDownload) {
                        Icon(LucideIcons.Download, null, Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Get")
                    }
                }
            }
        }
    }
}

@Composable
private fun VoskPackRow(
    spec: VoskModelSpec,
    isInstalled: Boolean,
    downloadState: VoskDownloadState?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp,
            if (isInstalled) VoxColors.Cyan.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(spec.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${spec.nativeName} · ${spec.sizeMb} MB · ${spec.license}" +
                            if (spec.note.isNotBlank()) " · ${spec.note}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when {
                    downloadState?.isDownloading == true || downloadState?.isExtracting == true -> {
                        IconButton(onClick = onCancel) {
                            Icon(LucideIcons.X, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                        }
                    }
                    isInstalled -> {
                        Icon(LucideIcons.CheckCircle, null, tint = VoxColors.Cyan, modifier = Modifier.size(18.dp))
                        IconButton(onClick = onDelete) {
                            Icon(LucideIcons.Trash2, contentDescription = "Delete", tint = VoxColors.Crimson, modifier = Modifier.size(18.dp))
                        }
                    }
                    else -> {
                        TextButton(onClick = onDownload) {
                            Icon(LucideIcons.Download, null, Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Get")
                        }
                    }
                }
            }

            if (downloadState != null) {
                Spacer(modifier = Modifier.height(6.dp))
                if (downloadState.isExtracting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Extracting model safely…", style = MaterialTheme.typography.labelSmall, color = VoxColors.Cyan)
                } else if (downloadState.isDownloading) {
                    LinearProgressIndicator(progress = { downloadState.progress }, modifier = Modifier.fillMaxWidth())
                    Text("${(downloadState.progress * 100).toInt()}% downloaded", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (!downloadState.error.isNullOrBlank()) {
                    Text(downloadState.error, style = MaterialTheme.typography.labelSmall, color = VoxColors.Crimson)
                }
            }
        }
    }
}

@Composable
private fun ModelsVoicePackRow(
    spec: VoicePackSpec,
    isInstalled: Boolean,
    isSelected: Boolean,
    isTesting: Boolean,
    dl: VoiceDownloadState?,
    onSelect: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isInstalled, onClick = onSelect),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            1.dp,
            when {
                isSelected && isInstalled -> YtColors.Blue
                isInstalled -> VoxColors.Emerald.copy(alpha = 0.4f)
                else -> MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(spec.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (spec.recommended) {
                            Text("BEST", color = YtColors.Blue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        "${spec.subtitle} · ${spec.voicesCount}v · ${spec.sizeMb} MB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${spec.languages} · ${spec.license}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                when {
                    dl?.isDownloading == true || dl?.isExtracting == true -> {
                        TextButton(onClick = onCancel) { Text("Cancel") }
                    }
                    isInstalled -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onTest, enabled = !isTesting) {
                                if (isTesting) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                else {
                                    Icon(LucideIcons.Volume2, null, Modifier.size(15.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Test", fontSize = 12.sp)
                                }
                            }
                            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                                Icon(LucideIcons.Trash2, contentDescription = "Delete", tint = VoxColors.Crimson, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                    else -> {
                        TextButton(onClick = onDownload) {
                            Icon(LucideIcons.Download, null, Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (!dl?.error.isNullOrBlank()) "Retry" else "Get")
                        }
                    }
                }
            }

            if (dl != null) {
                if (dl.isDownloading || dl.isExtracting) {
                    LinearProgressIndicator(
                        progress = { dl.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                    )
                    val msg = if (dl.isExtracting) {
                        "Extracting & verifying model files…"
                    } else {
                        val gotMb = dl.bytesDownloaded / 1_048_576f
                        val totMb = dl.totalBytes.coerceAtLeast(1L) / 1_048_576f
                        String.format(Locale.US, "%.1f / %.1f MB (%.0f%%) · %.1f MB/s", gotMb, totMb, dl.progress * 100f, dl.speedMbps)
                    }
                    Text(msg, style = MaterialTheme.typography.labelSmall, color = YtColors.Blue)
                } else if (!dl.error.isNullOrBlank()) {
                    Text(dl.error, style = MaterialTheme.typography.labelSmall, color = VoxColors.Crimson)
                }
            }
        }
    }
}
