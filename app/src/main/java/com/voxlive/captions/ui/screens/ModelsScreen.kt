package com.voxlive.captions.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.data.model.LanguageInfo
import com.voxlive.captions.data.model.VoskDownloadState
import com.voxlive.captions.data.model.VoskModelSpec
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.VoxColors

@Composable
fun ModelsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val mlKitDownloaded by viewModel.mlKitDownloaded.collectAsState()
    val mlKitBusy by viewModel.mlKitBusy.collectAsState()
    val voskInstalled by viewModel.voskInstalledIds.collectAsState()
    val voskDownloads by viewModel.voskDownloads.collectAsState()

    var tabIndex by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }

    val voskMb = remember(voskInstalled) { viewModel.totalVoskStorageMb() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp)
    ) {
        Column(modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)) {
            Text("Offline Packs", style = MaterialTheme.typography.headlineLarge)
            Text(
                text = "100% free · ${mlKitDownloaded.size} translate packs · ${voskInstalled.size} Vosk speech packs ($voskMb MB)",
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
                text = { Text("Translate (ML Kit · ${LanguageCatalog.mlKitLanguages.size})") }
            )
            Tab(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                text = { Text("Speech (Vosk · ${LanguageCatalog.voskModels.size})") }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Filter languages…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (tabIndex == 0) {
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
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.OfflineBolt, null, tint = VoxColors.Emerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "ML Kit neural packs (~30 MB each) translate completely offline in ~25ms with zero API keys.",
                        style = MaterialTheme.typography.bodyMedium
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
        } else {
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
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.OfflineBolt, null, tint = VoxColors.Cyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Vosk packs enable zero-beep continuous offline Mic AND universal Android 10+ App Audio capture (YouTube, Zoom, Podcasts).",
                        style = MaterialTheme.typography.bodyMedium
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
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (isDownloaded) VoxColors.Emerald.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                isBusy -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                isDownloaded -> {
                    Icon(Icons.Rounded.CheckCircle, null, tint = VoxColors.Emerald, modifier = Modifier.size(20.dp))
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = VoxColors.Crimson)
                    }
                }
                else -> {
                    TextButton(onClick = onDownload) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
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
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (isInstalled) VoxColors.Cyan.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                        }
                    }
                    isInstalled -> {
                        Icon(Icons.Rounded.CheckCircle, null, tint = VoxColors.Cyan, modifier = Modifier.size(20.dp))
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = VoxColors.Crimson)
                        }
                    }
                    else -> {
                        TextButton(onClick = onDownload) {
                            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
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
                    LinearProgressIndicator(
                        progress = { downloadState.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "${(downloadState.progress * 100).toInt()}% downloaded",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (!downloadState.error.isNullOrBlank()) {
                    Text(
                        downloadState.error,
                        style = MaterialTheme.typography.labelSmall,
                        color = VoxColors.Crimson
                    )
                }
            }
        }
    }
}
