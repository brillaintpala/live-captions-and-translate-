package com.voxlive.captions.ui.screens

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxlive.captions.data.model.LanguageCatalog
import com.voxlive.captions.ui.components.LanguagePickerSheet
import com.voxlive.captions.ui.state.ConversationMessage
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.VoxColors

@Composable
fun ConversationScreen(
    viewModel: MainViewModel,
    onEnsureMicPermission: (onGranted: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val messages by viewModel.conversation.collectAsState()
    val activeSide by viewModel.activeConverseSide.collectAsState()
    val mlKitDownloaded by viewModel.mlKitDownloaded.collectAsState()

    var flipTopPanel by remember { mutableStateOf(true) }
    var showPickA by remember { mutableStateOf(false) }
    var showPickB by remember { mutableStateOf(false) }
    var typeForSide by remember { mutableStateOf<Boolean?>(null) }
    var typedText by remember { mutableStateOf("") }
    var livePartial by remember { mutableStateOf("") }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(Unit) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) {
                livePartial = ""
                viewModel.setActiveConverseSide(null)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                livePartial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
            }

            override fun onResults(results: Bundle?) {
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                val side = viewModel.activeConverseSide.value ?: true
                livePartial = ""
                viewModel.setActiveConverseSide(null)
                if (spoken.isNotBlank()) {
                    viewModel.submitConversationUtterance(side, spoken)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        onDispose {
            runCatching { recognizer?.destroy() }
        }
    }

    fun startTurn(fromSideA: Boolean) {
        if (activeSide == fromSideA) {
            runCatching { recognizer?.stopListening() }
            viewModel.setActiveConverseSide(null)
            return
        }
        if (recognizer == null) {
            viewModel.notify("System speech recognizer unavailable")
            return
        }
        onEnsureMicPermission {
            // Stop foreground service temporarily if running to avoid mic contention
            viewModel.pauseLiveService()
            val langCode = if (fromSideA) settings.sourceLang else settings.targetLang
            val info = LanguageCatalog.findByCode(langCode)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                if (langCode != LanguageCatalog.AUTO_DETECT_CODE) {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, info.bcp47.ifBlank { langCode })
                }
            }
            livePartial = ""
            viewModel.setActiveConverseSide(fromSideA)
            runCatching { recognizer.startListening(intent) }
                .onFailure {
                    viewModel.setActiveConverseSide(null)
                    viewModel.notify("Could not start microphone")
                }
        }
    }

    val langA = LanguageCatalog.findByCode(settings.sourceLang)
    val langB = LanguageCatalog.findByCode(settings.targetLang)
    val latestForB = messages.lastOrNull { it.fromSideA }?.translated.orEmpty()
    val latestForA = messages.lastOrNull { !it.fromSideA }?.translated.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top Face-to-Face panel (Side B — rotated 180° for the person across the table)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.32f)
                .rotate(if (flipTopPanel) 180f else 0f),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(
                width = if (activeSide == false) 2.dp else 1.dp,
                color = if (activeSide == false) VoxColors.Emerald else MaterialTheme.colorScheme.outline
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        activeSide == false && livePartial.isNotBlank() -> livePartial
                        latestForB.isNotBlank() -> latestForB
                        else -> "Tap mic & speak ${langB.name}"
                    },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { showPickB = true }) {
                        Text(langB.name, fontWeight = FontWeight.Bold, color = VoxColors.Emerald)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(onClick = { typeForSide = false }) {
                            Icon(Icons.Rounded.Keyboard, contentDescription = "Type for B")
                        }
                        Button(
                            onClick = { startTurn(false) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (activeSide == false) VoxColors.Crimson else VoxColors.Emerald,
                                contentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                if (activeSide == false) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (activeSide == false) "Stop" else "Speak", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Center toolbar & conversation history
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Face-to-Face", style = MaterialTheme.typography.titleMedium)
            Row {
                IconButton(onClick = { flipTopPanel = !flipTopPanel }) {
                    Icon(
                        Icons.Rounded.FlipCameraAndroid,
                        contentDescription = "Flip top screen",
                        tint = if (flipTopPanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = viewModel::swapLanguages) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap")
                }
                if (messages.isNotEmpty()) {
                    IconButton(onClick = viewModel::clearConversation) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear")
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.36f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            reverseLayout = false
        ) {
            items(messages, key = { it.id }) { msg ->
                ConversationBubble(
                    msg = msg,
                    onSpeak = { viewModel.speak(msg.translated, msg.targetLang) }
                )
            }
        }

        // Bottom panel (Side A — You)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.32f),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(
                width = if (activeSide == true) 2.dp else 1.dp,
                color = if (activeSide == true) VoxColors.Cyan else MaterialTheme.colorScheme.outline
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        activeSide == true && livePartial.isNotBlank() -> livePartial
                        latestForA.isNotBlank() -> latestForA
                        else -> "Tap mic & speak ${langA.name}"
                    },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { showPickA = true }) {
                        Text(langA.name, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(onClick = { typeForSide = true }) {
                            Icon(Icons.Rounded.Keyboard, contentDescription = "Type for A")
                        }
                        Button(
                            onClick = { startTurn(true) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (activeSide == true) VoxColors.Crimson else MaterialTheme.colorScheme.primary,
                                contentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                if (activeSide == true) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (activeSide == true) "Stop" else "Speak", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showPickA) {
        LanguagePickerSheet(
            title = "Your Language",
            selectedCode = settings.sourceLang,
            favoriteCodes = settings.favoriteLangs,
            includeAuto = true,
            downloadedMlKitCodes = mlKitDownloaded,
            onSelect = viewModel::setSourceLang,
            onDismiss = { showPickA = false }
        )
    }

    if (showPickB) {
        LanguagePickerSheet(
            title = "Partner Language",
            selectedCode = settings.targetLang,
            favoriteCodes = settings.favoriteLangs,
            includeAuto = false,
            downloadedMlKitCodes = mlKitDownloaded,
            onSelect = viewModel::setTargetLang,
            onDismiss = { showPickB = false }
        )
    }

    typeForSide?.let { side ->
        AlertDialog(
            onDismissRequest = {
                typeForSide = null
                typedText = ""
            },
            title = { Text("Type (${if (side) langA.name else langB.name})") },
            text = {
                OutlinedTextField(
                    value = typedText,
                    onValueChange = { typedText = it },
                    placeholder = { Text("Enter message to translate & speak…") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val t = typedText.trim()
                    if (t.isNotEmpty()) viewModel.submitConversationUtterance(side, t)
                    typeForSide = null
                    typedText = ""
                }) { Text("Translate & Speak") }
            },
            dismissButton = {
                TextButton(onClick = {
                    typeForSide = null
                    typedText = ""
                }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ConversationBubble(
    msg: ConversationMessage,
    onSpeak: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (msg.fromSideA) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            color = if (msg.fromSideA) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = msg.original,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = msg.translated,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                IconButton(onClick = onSpeak, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
