package com.voxlive.captions.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voxlive.captions.data.model.TranscriptSession
import com.voxlive.captions.engine.text.ExportFormat
import com.voxlive.captions.engine.text.TextProcessor
import com.voxlive.captions.ui.components.CaptionCard
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.VoxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val sessions by viewModel.sessions.collectAsState()
    val settings by viewModel.settings.collectAsState()

    var query by remember { mutableStateOf("") }
    var starredOnly by remember { mutableStateOf(false) }
    var openedSessionId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<TranscriptSession?>(null) }
    var renameText by remember { mutableStateOf("") }
    var exportTarget by remember { mutableStateOf<TranscriptSession?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val openedSession = remember(sessions, openedSessionId) {
        sessions.firstOrNull { it.id == openedSessionId }
    }

    if (openedSession != null) {
        SessionDetailView(
            session = openedSession,
            settings = settings,
            onBack = { openedSessionId = null },
            onExport = { exportTarget = openedSession },
            onRename = {
                renameTarget = openedSession
                renameText = openedSession.title
            },
            onDelete = {
                viewModel.deleteSession(openedSession.id)
                openedSessionId = null
            },
            onToggleStar = { segId -> viewModel.toggleStarInSession(openedSession.id, segId) },
            onCopy = viewModel::copyText,
            onSpeak = viewModel::speak,
            onShare = viewModel::shareText,
            modifier = modifier
        )
    } else {
        val filtered = remember(sessions, query, starredOnly) {
            val q = query.trim().lowercase()
            sessions.filter { s ->
                val starMatch = !starredOnly || s.starredCount > 0
                val textMatch = q.isEmpty() ||
                    s.title.lowercase().contains(q) ||
                    s.segments.any {
                        it.originalText.lowercase().contains(q) ||
                            it.translatedText.lowercase().contains(q)
                    }
                starMatch && textMatch
            }
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Transcripts",
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f)
                )
                if (sessions.isNotEmpty()) {
                    TextButton(onClick = { confirmClearAll = true }) {
                        Text("Clear All", color = VoxColors.Crimson)
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search sessions, quotes, translations…") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !starredOnly,
                    onClick = { starredOnly = false },
                    label = { Text("All (${sessions.size})") }
                )
                FilterChip(
                    selected = starredOnly,
                    onClick = { starredOnly = true },
                    leadingIcon = { Icon(Icons.Rounded.Star, null, Modifier.size(16.dp), tint = VoxColors.Amber) },
                    label = { Text("Starred") }
                )
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Rounded.History,
                            null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            if (sessions.isEmpty()) "No saved transcripts yet" else "No matching transcripts",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Live caption sessions auto-save here for SRT/VTT/TXT export.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filtered, key = { it.id }) { session ->
                        SessionCard(
                            session = session,
                            onClick = { openedSessionId = session.id },
                            onExport = { exportTarget = session },
                            onRename = {
                                renameTarget = session
                                renameText = session.title
                            },
                            onDelete = { viewModel.deleteSession(session.id) }
                        )
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Session") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.renameSession(target.id, renameText)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear all transcripts?") },
            text = { Text("All saved caption sessions on this device will be permanently removed.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.clearAllSessions()
                    confirmClearAll = false
                }) { Text("Delete All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            }
        )
    }

    exportTarget?.let { target ->
        var incOrig by remember { mutableStateOf(true) }
        var incTrans by remember { mutableStateOf(true) }
        ModalBottomSheet(
            onDismissRequest = { exportTarget = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Export \"${target.title}\"", style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = incOrig, onCheckedChange = { incOrig = it })
                    Text("Original")
                    Spacer(modifier = Modifier.width(12.dp))
                    Checkbox(checked = incTrans, onCheckedChange = { incTrans = it })
                    Text("Translated")
                }
                ExportFormat.entries.forEach { fmt ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.exportAndShareSession(target, fmt, incOrig, incTrans)
                                exportTarget = null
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
}

@Composable
private fun SessionCard(
    session: TranscriptSession,
    onClick: () -> Unit,
    onExport: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${TextProcessor.formatShortDate(session.updatedAtMs)} · ${session.sourceLang.uppercase()}→${session.targetLang.uppercase()} · ${session.segments.size} lines · ${session.wordCount} words",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (session.starredCount > 0) {
                    Icon(Icons.Rounded.Star, null, tint = VoxColors.Amber, modifier = Modifier.size(16.dp))
                    Text("${session.starredCount}", style = MaterialTheme.typography.labelSmall, color = VoxColors.Amber)
                }
            }
            session.segments.firstOrNull()?.let { first ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = first.translatedText.ifBlank { first.originalText },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onRename, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onExport, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = "Export", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = VoxColors.Crimson, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SessionDetailView(
    session: TranscriptSession,
    settings: com.voxlive.captions.data.model.AppSettings,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onToggleStar: (String) -> Unit,
    onCopy: (String) -> Unit,
    onSpeak: (String, String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var innerQuery by remember { mutableStateOf("") }
    val filtered = remember(session.segments, innerQuery) {
        val q = innerQuery.trim().lowercase()
        if (q.isEmpty()) session.segments
        else session.segments.filter {
            it.originalText.lowercase().contains(q) || it.translatedText.lowercase().contains(q)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(session.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${session.sourceLang.uppercase()}→${session.targetLang.uppercase()} · ${session.segments.size} lines",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onRename) { Icon(Icons.Rounded.Edit, null) }
            IconButton(onClick = onExport) { Icon(Icons.Rounded.FileDownload, null) }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, null, tint = VoxColors.Crimson) }
        }
        OutlinedTextField(
            value = innerQuery,
            onValueChange = { innerQuery = it },
            placeholder = { Text("Filter lines inside this transcript…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(filtered, key = { it.id }) { seg ->
                CaptionCard(
                    segment = seg,
                    settings = settings,
                    onToggleStar = { onToggleStar(seg.id) },
                    onCopy = { onCopy("${seg.originalText}\n${seg.translatedText}".trim()) },
                    onSpeak = {
                        onSpeak(
                            seg.translatedText.ifBlank { seg.originalText },
                            if (seg.translatedText.isNotBlank()) seg.targetLang else seg.sourceLang
                        )
                    },
                    onShare = { onShare("${seg.originalText}\n→ ${seg.translatedText}".trim()) }
                )
            }
        }
    }
}
