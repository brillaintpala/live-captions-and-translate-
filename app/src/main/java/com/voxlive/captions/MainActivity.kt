package com.voxlive.captions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.service.MediaProjectionHolder
import com.voxlive.captions.ui.navigation.VoxTab
import com.voxlive.captions.ui.screens.ConversationScreen
import com.voxlive.captions.ui.screens.HistoryScreen
import com.voxlive.captions.ui.screens.LiveScreen
import com.voxlive.captions.ui.screens.ModelsScreen
import com.voxlive.captions.ui.screens.SettingsScreen
import com.voxlive.captions.ui.screens.YouTubePlayerScreen
import com.voxlive.captions.ui.state.MainViewModel
import com.voxlive.captions.ui.theme.VoxLiveTheme
import com.voxlive.captions.engine.youtube.SubtitleParser

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private var pendingMicAction: (() -> Unit)? = null
    private var pendingYouTubeLaunchAfterProjection = false
    private var pendingOpenYouTubeAfterStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val app = remember { applicationContext as VoxLiveApp }
            val sessionStore = app.videoSessionStore
            val initialActiveState = remember { sessionStore.loadActiveState() }
            val settings by viewModel.settings.collectAsState()
            val studioUi by app.studioPlayerManager.ui.collectAsState()
            var selectedTabName by rememberSaveable { mutableStateOf(initialActiveState.lastTab) }
            val selectedTab = runCatching { VoxTab.valueOf(selectedTabName) }.getOrDefault(VoxTab.LIVE)
            var directYouTubeUrl by remember {
                mutableStateOf(
                    when {
                        intent?.action == ACTION_OPEN_STUDIO && studioUi.media != null -> studioUi.media!!.sourceUrl
                        initialActiveState.lastScreen == "PLAYER" && initialActiveState.lastVideoUrl.isNotBlank() -> initialActiveState.lastVideoUrl
                        studioUi.media != null && studioUi.userWantsPlaying -> studioUi.media!!.sourceUrl
                        else -> null
                    }
                )
            }

            fun openStudioPlayer(url: String) {
                directYouTubeUrl = url
                sessionStore.saveActiveState(
                    com.voxlive.captions.data.storage.ActiveAppState(
                        lastScreen = "PLAYER",
                        lastTab = selectedTabName,
                        lastVideoUrl = url
                    )
                )
            }

            fun closeStudioPlayer() {
                directYouTubeUrl = null
                sessionStore.saveActiveState(
                    com.voxlive.captions.data.storage.ActiveAppState(
                        lastScreen = "MAIN",
                        lastTab = selectedTabName,
                        lastVideoUrl = studioUi.media?.sourceUrl.orEmpty()
                    )
                )
            }

            // Apply Keep Screen On dynamically from settings
            LaunchedEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            val mediaProjectionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val isYtMode = pendingYouTubeLaunchAfterProjection
                val openYt = pendingOpenYouTubeAfterStart
                pendingYouTubeLaunchAfterProjection = false
                pendingOpenYouTubeAfterStart = false
                if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                    MediaProjectionHolder.store(result.resultCode, result.data)
                    viewModel.setAudioSource(AudioSourceMode.INTERNAL_AUDIO)
                    if (isYtMode) {
                        viewModel.startYouTubeOverlayService()
                        if (openYt) viewModel.launchYouTubeApp()
                    } else {
                        viewModel.startLiveService()
                    }
                } else {
                    viewModel.notify("App audio capture permission cancelled")
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
                    hasMicPermission()
                if (micGranted) {
                    val action = pendingMicAction
                    pendingMicAction = null
                    action?.invoke()
                } else {
                    pendingMicAction = null
                    viewModel.notify("Microphone permission is needed for live captions")
                }
            }

            fun ensureMicPermission(action: () -> Unit) {
                val needed = mutableListOf<String>()
                if (!hasMicPermission()) needed.add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    needed.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (needed.isEmpty()) {
                    action()
                } else {
                    pendingMicAction = action
                    permissionLauncher.launch(needed.toTypedArray())
                }
            }

            fun requestStartCapture(mode: AudioSourceMode) {
                ensureMicPermission {
                    if (mode == AudioSourceMode.INTERNAL_AUDIO) {
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            viewModel.notify("App Audio capture requires Android 10 or newer")
                            return@ensureMicPermission
                        }
                        if (MediaProjectionHolder.hasConsent()) {
                            viewModel.startLiveService()
                        } else {
                            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
                        }
                    } else {
                        MediaProjectionHolder.clear()
                        viewModel.setAudioSource(AudioSourceMode.MICROPHONE)
                        viewModel.startLiveService()
                    }
                }
            }

            fun openOverlaySettings() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    runCatching { startActivity(intent) }
                }
            }

            fun requestOverlayToggle() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                    viewModel.notify("Enable 'Display over other apps' for floating captions")
                    openOverlaySettings()
                    return
                }
                ensureMicPermission {
                    viewModel.toggleOverlay()
                }
            }

            fun requestYouTubeMode(mode: AudioSourceMode, openYouTubeApp: Boolean) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                    viewModel.notify("First enable 'Display over other apps' so captions float over YouTube")
                    openOverlaySettings()
                    return
                }
                ensureMicPermission {
                    if (mode == AudioSourceMode.INTERNAL_AUDIO) {
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            viewModel.notify("Internal App Audio needs Android 10+ — switching to Room Mic")
                            MediaProjectionHolder.clear()
                            viewModel.setAudioSource(AudioSourceMode.MICROPHONE)
                            viewModel.startYouTubeOverlayService()
                            if (openYouTubeApp) viewModel.launchYouTubeApp()
                            return@ensureMicPermission
                        }
                        if (MediaProjectionHolder.hasConsent()) {
                            viewModel.setAudioSource(AudioSourceMode.INTERNAL_AUDIO)
                            viewModel.startYouTubeOverlayService()
                            if (openYouTubeApp) viewModel.launchYouTubeApp()
                        } else {
                            pendingYouTubeLaunchAfterProjection = true
                            pendingOpenYouTubeAfterStart = openYouTubeApp
                            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
                        }
                    } else {
                        MediaProjectionHolder.clear()
                        viewModel.setAudioSource(AudioSourceMode.MICROPHONE)
                        viewModel.startYouTubeOverlayService()
                        if (openYouTubeApp) viewModel.launchYouTubeApp()
                    }
                }
            }

            LaunchedEffect(intent?.action, intent?.getStringExtra(Intent.EXTRA_TEXT)) {
                when (intent?.action) {
                    ACTION_QUICK_START -> {
                        intent.action = null
                        requestStartCapture(settings.audioSource)
                    }
                    ACTION_OPEN_STUDIO -> {
                        intent.action = null
                        openStudioPlayer(studioUi.media?.sourceUrl.orEmpty())
                    }
                    Intent.ACTION_SEND -> {
                        val shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                        val url = SubtitleParser.extractUrl(shared)
                        if (url != null) {
                            intent.action = null
                            openStudioPlayer(url)
                        }
                    }
                }
            }

            VoxLiveTheme(themeStyle = settings.themeStyle) {
                val activeDirectUrl = directYouTubeUrl
                if (activeDirectUrl != null) {
                    Scaffold(containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
                        YouTubePlayerScreen(
                            initialUrl = activeDirectUrl,
                            viewModel = viewModel,
                            onBack = { closeStudioPlayer() },
                            onOpenModelsVoices = {
                                selectedTabName = VoxTab.OFFLINE.name
                                closeStudioPlayer()
                            },
                            onSwitchToOverlayFallback = { mode ->
                                closeStudioPlayer()
                                requestYouTubeMode(mode, openYouTubeApp = false)
                            },
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                } else {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                            ) {
                                studioUi.media?.let { activeMedia ->
                                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { openStudioPlayer(activeMedia.sourceUrl) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = com.voxlive.captions.ui.theme.LucideIcons.Clapperboard,
                                            contentDescription = null,
                                            tint = androidx.compose.ui.graphics.Color(0xFF3EA6FF),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = activeMedia.title,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = if (studioUi.userWantsPlaying) "Streaming in background · Tap to return" else "Paused · Tap to resume",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        Icon(
                                            imageVector = if (studioUi.userWantsPlaying) com.voxlive.captions.ui.theme.LucideIcons.Pause else com.voxlive.captions.ui.theme.LucideIcons.Play,
                                            contentDescription = "Play/Pause",
                                            tint = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clickable { app.studioPlayerManager.playPauseToggle() }
                                        )
                                        Icon(
                                            imageVector = com.voxlive.captions.ui.theme.LucideIcons.X,
                                            contentDescription = "Stop",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable { app.studioPlayerManager.clearActiveVideoAndStop() }
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VoxTab.entries.forEach { tab ->
                                        val selected = selectedTab == tab
                                        val tint = if (selected) MaterialTheme.colorScheme.onBackground
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(54.dp)
                                                .clickable {
                                                    selectedTabName = tab.name
                                                    sessionStore.saveActiveState(
                                                        com.voxlive.captions.data.storage.ActiveAppState(
                                                            lastScreen = "MAIN",
                                                            lastTab = tab.name,
                                                            lastVideoUrl = ""
                                                        )
                                                    )
                                                },
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = tab.label,
                                                tint = tint,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = tab.label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp
                                                ),
                                                color = tint,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        when (selectedTab) {
                            VoxTab.LIVE -> LiveScreen(
                                viewModel = viewModel,
                                onRequestStart = ::requestStartCapture,
                                onRequestOverlay = ::requestOverlayToggle,
                                onRequestYouTubeMode = ::requestYouTubeMode,
                                onOpenDirectYouTube = { openStudioPlayer("") },
                                onOpenOverlayPermission = ::openOverlaySettings,
                                modifier = Modifier.padding(innerPadding)
                            )
                            VoxTab.CONVERSE -> ConversationScreen(
                                viewModel = viewModel,
                                onEnsureMicPermission = ::ensureMicPermission,
                                modifier = Modifier.padding(innerPadding)
                            )
                            VoxTab.HISTORY -> HistoryScreen(
                                viewModel = viewModel,
                                modifier = Modifier.padding(innerPadding)
                            )
                            VoxTab.OFFLINE -> ModelsScreen(
                                viewModel = viewModel,
                                modifier = Modifier.padding(innerPadding)
                            )
                            VoxTab.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                onOpenOverlayPermission = ::openOverlaySettings,
                                modifier = Modifier.padding(innerPadding)
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        const val ACTION_QUICK_START = "com.voxlive.captions.QUICK_START"
        const val ACTION_OPEN_STUDIO = "com.voxlive.captions.OPEN_STUDIO"
    }
}
