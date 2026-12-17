package com.voxlive.captions

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.model.RuntimeState
import com.voxlive.captions.data.prefs.SettingsRepository
import com.voxlive.captions.data.storage.SessionRepository
import com.voxlive.captions.data.storage.VideoSessionStore
import com.voxlive.captions.engine.ai.AiDubController
import com.voxlive.captions.engine.ai.SherpaTtsEngine
import com.voxlive.captions.engine.ai.VoicePackManager
import com.voxlive.captions.engine.ffmpeg.FFmpegStudioEngine
import com.voxlive.captions.engine.speech.VoskModelManager
import com.voxlive.captions.engine.translation.MlKitTranslator
import com.voxlive.captions.engine.translation.TranslationCoordinator
import com.voxlive.captions.engine.tts.TtsSpeaker
import com.voxlive.captions.engine.youtube.StudioPlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class VoxLiveApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var sessionRepository: SessionRepository
        private set
    lateinit var voskModelManager: VoskModelManager
        private set
    lateinit var mlKitTranslator: MlKitTranslator
        private set
    lateinit var translationCoordinator: TranslationCoordinator
        private set
    lateinit var ttsSpeaker: TtsSpeaker
        private set
    lateinit var voicePackManager: VoicePackManager
        private set
    lateinit var sherpaTtsEngine: SherpaTtsEngine
        private set
    lateinit var aiDubController: AiDubController
        private set
    lateinit var videoSessionStore: VideoSessionStore
        private set
    lateinit var ffmpegStudioEngine: FFmpegStudioEngine
        private set
    lateinit var studioPlayerManager: StudioPlayerManager
        private set

    val runtimeState = MutableStateFlow(RuntimeState())
    private val _currentSettings = MutableStateFlow(AppSettings())
    val currentSettings: StateFlow<AppSettings> = _currentSettings.asStateFlow()

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()

        settingsRepository = SettingsRepository(this)
        sessionRepository = SessionRepository(this)
        voskModelManager = VoskModelManager(this)
        mlKitTranslator = MlKitTranslator()
        translationCoordinator = TranslationCoordinator(mlKitTranslator)
        ttsSpeaker = TtsSpeaker(this)
        voicePackManager = VoicePackManager(this)
        sherpaTtsEngine = SherpaTtsEngine()
        aiDubController = AiDubController(this, voicePackManager, sherpaTtsEngine, ttsSpeaker)
        videoSessionStore = VideoSessionStore(this)
        ffmpegStudioEngine = FFmpegStudioEngine(this)
        studioPlayerManager = StudioPlayerManager(
            context = this,
            sessionStore = videoSessionStore,
            dubController = aiDubController,
            translationCoordinator = translationCoordinator,
            settingsProvider = { _currentSettings.value },
            bestVoskDirProvider = { lang ->
                voskModelManager.getBestInstalledForLang(lang)?.first
                    ?: voskModelManager.getBestInstalledForLang("auto")?.first
            }
        )

        appScope.launch {
            sessionRepository.loadAll()
        }
        appScope.launch {
            settingsRepository.settingsFlow.collect { latest ->
                _currentSettings.value = latest
            }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onTerminate() {
        studioPlayerManager.release()
        aiDubController.release()
        mlKitTranslator.close()
        ttsSpeaker.shutdown()
        sherpaTtsEngine.release()
        super.onTerminate()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
                setSound(null, null)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "voxlive_live_captions"
        lateinit var instance: VoxLiveApp
            private set
    }
}
