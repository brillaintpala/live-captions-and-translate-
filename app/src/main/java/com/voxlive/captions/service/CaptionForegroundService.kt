package com.voxlive.captions.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.voxlive.captions.MainActivity
import com.voxlive.captions.R
import com.voxlive.captions.VoxLiveApp
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.CaptionSegment
import com.voxlive.captions.data.model.CaptureStatus
import com.voxlive.captions.data.model.SpeechEngineMode
import com.voxlive.captions.data.model.TranscriptSession
import com.voxlive.captions.engine.speech.AndroidSpeechEngine
import com.voxlive.captions.engine.speech.SpeechEngine
import com.voxlive.captions.engine.speech.SpeechEngineListener
import com.voxlive.captions.engine.speech.VoskSpeechEngine
import com.voxlive.captions.engine.text.TextProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class CaptionForegroundService : Service(), SpeechEngineListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var app: VoxLiveApp
    private lateinit var overlayManager: OverlayManager

    private var speechEngine: SpeechEngine? = null
    private var mediaProjection: MediaProjection? = null
    private var partialTranslateJob: Job? = null
    private var settingsObserverJob: Job? = null
    private var sessionCreatedAtMs = 0L
    private var activeSessionId = ""
    private var lastFinalNormalized = ""
    private var lastAudioTag = ""
    private var lastRestartConfigKey = ""
    private var isPaused = false

    override fun onCreate() {
        super.onCreate()
        app = application as VoxLiveApp
        overlayManager = OverlayManager(
            context = this,
            onTogglePause = { if (isPaused) resumeCapture() else pauseCapture() },
            onSwapLanguages = { swapLanguages() },
            onFontDelta = { delta ->
                serviceScope.launch {
                    app.settingsRepository.update { s ->
                        s.copy(overlayFontSizeSp = (s.overlayFontSizeSp + delta).coerceIn(12f, 34f))
                    }
                }
            },
            onClose = { hideOverlay() },
            onOpenApp = { openMainActivity() }
        )
        settingsObserverJob = serviceScope.launch {
            app.currentSettings.collect { settings ->
                if (overlayManager.isShowing) {
                    overlayManager.update(settings, app.runtimeState.value)
                }
                // Restart active speech engine automatically if user changes engine/source language live
                val state = app.runtimeState.value
                val configKey = "${settings.speechEngine}|${settings.sourceLang}|${settings.audioSource}|${settings.muteBeepSound}"
                if (state.status == CaptureStatus.LISTENING && lastRestartConfigKey.isNotEmpty() && configKey != lastRestartConfigKey) {
                    restartSpeechEngine(settings)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startCapture(forceOverlay = false)
            ACTION_START_YOUTUBE_MODE -> startCapture(forceOverlay = true)
            ACTION_PAUSE -> pauseCapture()
            ACTION_RESUME -> resumeCapture()
            ACTION_TOGGLE_OVERLAY -> toggleOverlay()
            ACTION_SHOW_OVERLAY -> showOverlay()
            ACTION_HIDE_OVERLAY -> hideOverlay()
            ACTION_STOP -> stopCaptureAndSelf()
            ACTION_RESTART_ENGINE -> {
                if (app.runtimeState.value.status == CaptureStatus.LISTENING) {
                    restartSpeechEngine(app.currentSettings.value)
                }
            }
            else -> {
                if (app.runtimeState.value.status == CaptureStatus.IDLE) {
                    startCapture(forceOverlay = false)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (overlayManager.isShowing) {
            overlayManager.refreshLayoutForOrientation(app.currentSettings.value)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startCapture(forceOverlay: Boolean = false) {
        val settings = app.currentSettings.value
        val needsProjection = settings.audioSource == AudioSourceMode.INTERNAL_AUDIO

        val fgType = when {
            needsProjection && MediaProjectionHolder.hasConsent() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            needsProjection && MediaProjectionHolder.hasConsent() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            else -> 0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(isPaused = false), fgType)
        } catch (e: Exception) {
            app.runtimeState.update {
                it.copy(
                    status = CaptureStatus.ERROR,
                    errorMessage = "Could not start foreground service: ${e.message}"
                )
            }
            stopSelf()
            return
        }

        if (activeSessionId.isEmpty()) {
            activeSessionId = UUID.randomUUID().toString()
            sessionCreatedAtMs = System.currentTimeMillis()
        }
        isPaused = false
        lastFinalNormalized = ""

        app.runtimeState.update {
            it.copy(
                status = CaptureStatus.STARTING,
                activeSessionId = activeSessionId,
                errorMessage = null,
                statusMessage = "Starting ${settings.speechEngine.label}…"
            )
        }

        if (needsProjection) {
            initMediaProjection()
        } else {
            releaseMediaProjection()
        }

        restartSpeechEngine(settings)

        if ((forceOverlay || settings.overlayAutoLaunch) && overlayManager.canDrawOverlays()) {
            showOverlay()
        }
        updateNotification(isPaused = false)
    }

    private fun initMediaProjection() {
        if (mediaProjection != null) return
        val data = MediaProjectionHolder.resultData ?: return
        val code = MediaProjectionHolder.resultCode
        if (code == 0) return
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager ?: return
        runCatching {
            val proj = mgr.getMediaProjection(code, data)
            proj.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    serviceScope.launch {
                        mediaProjection = null
                        MediaProjectionHolder.clear()
                        if (app.currentSettings.value.audioSource == AudioSourceMode.INTERNAL_AUDIO) {
                            onError("App audio capture stopped by system.", isFatal = true)
                        }
                    }
                }
            }, Handler(Looper.getMainLooper()))
            mediaProjection = proj
        }.onFailure { err ->
            MediaProjectionHolder.clear()
            onError("App audio projection failed: ${err.message}", isFatal = true)
        }
    }

    private fun releaseMediaProjection() {
        mediaProjection?.let { runCatching { it.stop() } }
        mediaProjection = null
    }

    private fun restartSpeechEngine(settings: AppSettings) {
        speechEngine?.stop()
        speechEngine = null
        lastRestartConfigKey = "${settings.speechEngine}|${settings.sourceLang}|${settings.audioSource}|${settings.muteBeepSound}"

        val engine = selectEngine(settings)
        if (engine == null) return

        speechEngine = engine
        app.runtimeState.update {
            it.copy(
                status = CaptureStatus.LISTENING,
                activeSpeechEngine = engine.engineLabel,
                errorMessage = null
            )
        }
        engine.start()
        if (overlayManager.isShowing) {
            overlayManager.update(settings, app.runtimeState.value)
        }
    }

    private fun selectEngine(settings: AppSettings): SpeechEngine? {
        // Internal App Audio mode: prefer Vosk offline PCM (works universally on Android 10+)
        if (settings.audioSource == AudioSourceMode.INTERNAL_AUDIO) {
            if (!MediaProjectionHolder.hasConsent() && mediaProjection == null) {
                onError("Tap Start again and approve App Audio capture.", isFatal = true)
                return null
            }
            val resolved = app.voskModelManager.getBestInstalledForLang(settings.sourceLang)
            if (resolved != null) {
                val (voskDir, spec) = resolved
                if (settings.sourceLang == "auto" && spec != null) {
                    app.runtimeState.update {
                        it.copy(statusMessage = "YouTube Audio · ${spec.displayName} offline pack")
                    }
                }
                return VoskSpeechEngine(
                    modelDir = voskDir,
                    audioSourceMode = AudioSourceMode.INTERNAL_AUDIO,
                    mediaProjection = mediaProjection,
                    vadThresholdDb = settings.vadThresholdDb,
                    listener = this
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return AndroidSpeechEngine(
                    context = this,
                    sourceLang = settings.sourceLang,
                    preferOnDevice = true,
                    audioSourceMode = AudioSourceMode.INTERNAL_AUDIO,
                    mediaProjection = mediaProjection,
                    muteBeep = false,
                    autoRestart = settings.autoRestart,
                    vadThresholdDb = settings.vadThresholdDb,
                    listener = this
                )
            }
            onError(
                "Download a Vosk Offline pack (in Offline tab) to caption internal app audio on this Android version.",
                isFatal = true
            )
            return null
        }

        // Microphone mode
        return when (settings.speechEngine) {
            SpeechEngineMode.VOSK_OFFLINE -> {
                val dir = app.voskModelManager.getInstalledDirForLang(settings.sourceLang)
                if (dir == null) {
                    app.runtimeState.update {
                        it.copy(statusMessage = "No Vosk pack for ${settings.sourceLang.uppercase()} — using Fast Speech")
                    }
                    AndroidSpeechEngine(
                        context = this,
                        sourceLang = settings.sourceLang,
                        preferOnDevice = false,
                        audioSourceMode = AudioSourceMode.MICROPHONE,
                        mediaProjection = null,
                        muteBeep = settings.muteBeepSound,
                        autoRestart = settings.autoRestart,
                        vadThresholdDb = settings.vadThresholdDb,
                        listener = this
                    )
                } else {
                    VoskSpeechEngine(
                        modelDir = dir,
                        audioSourceMode = AudioSourceMode.MICROPHONE,
                        mediaProjection = null,
                        vadThresholdDb = settings.vadThresholdDb,
                        listener = this
                    )
                }
            }
            SpeechEngineMode.ANDROID_ON_DEVICE -> AndroidSpeechEngine(
                context = this,
                sourceLang = settings.sourceLang,
                preferOnDevice = true,
                audioSourceMode = AudioSourceMode.MICROPHONE,
                mediaProjection = null,
                muteBeep = settings.muteBeepSound,
                autoRestart = settings.autoRestart,
                vadThresholdDb = settings.vadThresholdDb,
                listener = this
            )
            SpeechEngineMode.ANDROID_FAST -> AndroidSpeechEngine(
                context = this,
                sourceLang = settings.sourceLang,
                preferOnDevice = false,
                audioSourceMode = AudioSourceMode.MICROPHONE,
                mediaProjection = null,
                muteBeep = settings.muteBeepSound,
                autoRestart = settings.autoRestart,
                vadThresholdDb = settings.vadThresholdDb,
                listener = this
            )
        }
    }

    private fun pauseCapture() {
        isPaused = true
        speechEngine?.stop()
        speechEngine = null
        partialTranslateJob?.cancel()
        app.runtimeState.update {
            it.copy(
                status = CaptureStatus.PAUSED,
                partialOriginal = "",
                partialTranslated = "",
                waveformBars = List(32) { 0.06f },
                rmsDb = -60f,
                statusMessage = "Paused"
            )
        }
        updateNotification(isPaused = true)
        if (overlayManager.isShowing) {
            overlayManager.update(app.currentSettings.value, app.runtimeState.value)
        }
    }

    private fun resumeCapture() {
        if (!isPaused && app.runtimeState.value.status == CaptureStatus.LISTENING) return
        isPaused = false
        restartSpeechEngine(app.currentSettings.value)
        updateNotification(isPaused = false)
    }

    private fun swapLanguages() {
        serviceScope.launch {
            app.settingsRepository.update { s ->
                if (s.sourceLang == "auto") s
                else s.copy(sourceLang = s.targetLang, targetLang = s.sourceLang)
            }
        }
    }

    private fun toggleOverlay() {
        if (overlayManager.isShowing) hideOverlay() else showOverlay()
    }

    private fun showOverlay() {
        val ok = overlayManager.show(app.currentSettings.value, app.runtimeState.value)
        app.runtimeState.update {
            it.copy(
                isOverlayVisible = ok,
                statusMessage = if (ok) "Overlay active" else "Grant 'Display over other apps' permission"
            )
        }
    }

    private fun hideOverlay() {
        overlayManager.hide()
        app.runtimeState.update { it.copy(isOverlayVisible = false) }
    }

    private fun stopCaptureAndSelf() {
        partialTranslateJob?.cancel()
        speechEngine?.stop()
        speechEngine = null
        releaseMediaProjection()
        MediaProjectionHolder.clear()
        overlayManager.hide()
        persistCurrentSession()
        activeSessionId = ""

        app.runtimeState.update {
            it.copy(
                status = CaptureStatus.IDLE,
                partialOriginal = "",
                partialTranslated = "",
                waveformBars = List(32) { 0.06f },
                rmsDb = -60f,
                soundTag = "",
                isOverlayVisible = false,
                statusMessage = ""
            )
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // SpeechEngineListener callbacks
    override fun onPartial(text: String) {
        if (isPaused) return
        val settings = app.currentSettings.value
        val cleaned = TextProcessor.process(
            raw = text,
            smartPunctuation = settings.smartPunctuation,
            profanityFilter = settings.profanityFilter,
            glossary = settings.glossary,
            isFinal = false
        )
        if (cleaned.isEmpty()) return

        app.runtimeState.update { it.copy(partialOriginal = cleaned) }
        if (overlayManager.isShowing) {
            overlayManager.update(settings, app.runtimeState.value)
        }

        // Fast debounced partial translation so captions stay silky smooth without thrashing CPU
        partialTranslateJob?.cancel()
        partialTranslateJob = serviceScope.launch {
            delay(settings.partialTranslateDebounceMs.coerceIn(60L, 600L))
            val res = app.translationCoordinator.translate(
                text = cleaned,
                sourceLang = settings.sourceLang,
                targetLang = settings.targetLang,
                settings = settings,
                isPartial = true
            )
            if (app.runtimeState.value.partialOriginal == cleaned && res.text.isNotBlank()) {
                app.runtimeState.update {
                    it.copy(
                        partialTranslated = res.text,
                        detectedSourceLang = res.detectedLang.ifBlank { it.detectedSourceLang },
                        lastLatencyMs = res.latencyMs,
                        activeTranslationEngine = res.engine
                    )
                }
                if (overlayManager.isShowing) {
                    overlayManager.update(settings, app.runtimeState.value)
                }
            }
        }
    }

    override fun onFinal(text: String) {
        if (isPaused) return
        val settings = app.currentSettings.value
        val cleaned = TextProcessor.process(
            raw = text,
            smartPunctuation = settings.smartPunctuation,
            profanityFilter = settings.profanityFilter,
            glossary = settings.glossary,
            isFinal = true
        )
        if (cleaned.isEmpty()) return
        if (TextProcessor.isDuplicate(lastFinalNormalized, cleaned)) {
            app.runtimeState.update { it.copy(partialOriginal = "", partialTranslated = "") }
            return
        }
        lastFinalNormalized = cleaned
        partialTranslateJob?.cancel()

        val speakerIdx = app.runtimeState.value.currentSpeakerIndex
        val segId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val tentative = CaptionSegment(
            id = segId,
            originalText = cleaned,
            translatedText = "",
            sourceLang = settings.sourceLang,
            targetLang = settings.targetLang,
            timestampMs = now,
            durationMs = (cleaned.length * 62L).coerceIn(1600L, 6500L),
            speaker = "Speaker ${speakerIdx + 1}",
            speakerIndex = speakerIdx,
            soundTag = lastAudioTag
        )

        app.runtimeState.update {
            it.copy(
                segments = (it.segments + tentative).takeLast(600),
                partialOriginal = "",
                partialTranslated = ""
            )
        }
        if (overlayManager.isShowing) {
            overlayManager.update(settings, app.runtimeState.value)
        }

        serviceScope.launch {
            val res = app.translationCoordinator.translate(
                text = cleaned,
                sourceLang = settings.sourceLang,
                targetLang = settings.targetLang,
                settings = settings,
                isPartial = false
            )
            app.runtimeState.update { state ->
                val updated = state.segments.map { seg ->
                    if (seg.id == segId) {
                        seg.copy(
                            translatedText = res.text,
                            sourceLang = res.detectedLang.ifBlank { seg.sourceLang },
                            latencyMs = res.latencyMs,
                            translationEngine = res.engine.ifBlank { res.error.orEmpty() }
                        )
                    } else seg
                }
                state.copy(
                    segments = updated,
                    detectedSourceLang = res.detectedLang.ifBlank { state.detectedSourceLang },
                    lastLatencyMs = res.latencyMs,
                    activeTranslationEngine = res.engine
                )
            }
            if (overlayManager.isShowing) {
                overlayManager.update(app.currentSettings.value, app.runtimeState.value)
            }
            if (settings.ttsAutoSpeakLive && res.text.isNotBlank()) {
                app.ttsSpeaker.speak(
                    text = res.text,
                    langCode = settings.targetLang,
                    speechRate = settings.ttsSpeechRate,
                    pitch = settings.ttsPitch,
                    flush = false
                )
            }
            persistCurrentSession()
        }
    }

    override fun onAudioMetrics(rmsDb: Float, waveformBars: List<Float>, soundTag: String) {
        lastAudioTag = soundTag
        app.runtimeState.update {
            it.copy(rmsDb = rmsDb, waveformBars = waveformBars, soundTag = soundTag)
        }
    }

    override fun onStatus(message: String) {
        app.runtimeState.update { it.copy(statusMessage = message) }
    }

    override fun onError(message: String, isFatal: Boolean) {
        app.runtimeState.update {
            it.copy(
                errorMessage = message,
                status = if (isFatal) CaptureStatus.ERROR else it.status,
                statusMessage = message
            )
        }
        if (isFatal) {
            speechEngine?.stop()
            speechEngine = null
            updateNotification(isPaused = true)
        }
    }

    private fun persistCurrentSession() {
        val settings = app.currentSettings.value
        if (!settings.autoSaveSessions) return
        val segments = app.runtimeState.value.segments
        if (segments.isEmpty() || activeSessionId.isEmpty()) return
        val titleHint = segments.first().originalText.take(36).trim().ifEmpty { "Live Session" }
        val session = TranscriptSession(
            id = activeSessionId,
            title = titleHint,
            createdAtMs = sessionCreatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
            updatedAtMs = System.currentTimeMillis(),
            sourceLang = settings.sourceLang,
            targetLang = settings.targetLang,
            audioSource = settings.audioSource,
            segments = segments
        )
        serviceScope.launch {
            app.sessionRepository.upsertSession(session)
        }
    }

    private fun openMainActivity() {
        val i = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(i)
    }

    private fun updateNotification(isPaused: Boolean) {
        val mgr = getSystemService(NotificationManager::class.java)
        mgr?.notify(NOTIFICATION_ID, buildNotification(isPaused))
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseResumeAction = if (isPaused) {
            NotificationCompat.Action(
                0,
                getString(R.string.action_resume),
                serviceActionIntent(ACTION_RESUME, 1)
            )
        } else {
            NotificationCompat.Action(
                0,
                getString(R.string.action_pause),
                serviceActionIntent(ACTION_PAUSE, 1)
            )
        }
        val overlayAction = NotificationCompat.Action(
            0,
            getString(R.string.action_overlay),
            serviceActionIntent(ACTION_TOGGLE_OVERLAY, 2)
        )
        val stopAction = NotificationCompat.Action(
            0,
            getString(R.string.action_stop),
            serviceActionIntent(ACTION_STOP, 3)
        )

        val settings = app.currentSettings.value
        val contentText = "${settings.sourceLang.uppercase()} → ${settings.targetLang.uppercase()} · ${settings.speechEngine.label}"

        return NotificationCompat.Builder(this, VoxLiveApp.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_captions)
            .setContentTitle(getString(if (isPaused) R.string.notification_title_paused else R.string.notification_title_running))
            .setContentText(contentText)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setSilent(true)
            .addAction(pauseResumeAction)
            .addAction(overlayAction)
            .addAction(stopAction)
            .build()
    }

    private fun serviceActionIntent(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, CaptionForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    override fun onDestroy() {
        partialTranslateJob?.cancel()
        settingsObserverJob?.cancel()
        speechEngine?.stop()
        releaseMediaProjection()
        overlayManager.hide()
        persistCurrentSession()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.voxlive.captions.START"
        const val ACTION_START_YOUTUBE_MODE = "com.voxlive.captions.START_YOUTUBE_MODE"
        const val ACTION_PAUSE = "com.voxlive.captions.PAUSE"
        const val ACTION_RESUME = "com.voxlive.captions.RESUME"
        const val ACTION_STOP = "com.voxlive.captions.STOP"
        const val ACTION_TOGGLE_OVERLAY = "com.voxlive.captions.TOGGLE_OVERLAY"
        const val ACTION_SHOW_OVERLAY = "com.voxlive.captions.SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.voxlive.captions.HIDE_OVERLAY"
        const val ACTION_RESTART_ENGINE = "com.voxlive.captions.RESTART_ENGINE"

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, CaptionForegroundService::class.java).apply {
                this.action = action
            }
            if ((action == ACTION_START || action == ACTION_START_YOUTUBE_MODE) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
