package com.voxlive.captions.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.voxlive.captions.MainActivity
import com.voxlive.captions.R
import com.voxlive.captions.VoxLiveApp
import com.voxlive.captions.engine.youtube.NewPipeYouTubeEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps Video Dub Studio audio, AI Voice Dubbing & BLUE lecture skipping streaming nonstop
 * when the user presses Home, locks the screen, switches apps, or closes the UI.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class StudioPlaybackService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var app: VoxLiveApp
    private var refreshJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        app = application as VoxLiveApp
        createChannel()
        startRefreshLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = app.studioPlayerManager
        when (intent?.action) {
            ACTION_TOGGLE_PLAY -> manager.playPauseToggle()
            ACTION_REWIND -> manager.seekTo(manager.exoPlayer.currentPosition - 10_000L)
            ACTION_FORWARD -> manager.seekTo(manager.exoPlayer.currentPosition + 10_000L)
            ACTION_STOP -> {
                manager.clearActiveVideoAndStop()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        refreshJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startRefreshLoop() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            while (true) {
                val nm = getSystemService(NotificationManager::class.java)
                nm?.notify(NOTIF_ID, buildNotification())
                delay(1500L)
            }
        }
    }

    private fun buildNotification(): Notification {
        val st = app.studioPlayerManager.ui.value
        val s = app.currentSettings.value
        val dub = app.aiDubController.state.value
        val title = st.media?.title ?: "VoxLive Video Studio"
        val time = NewPipeYouTubeEngine.formatDuration(st.positionMs / 1000L)
        val status = buildList {
            add(time)
            if (s.ytDubEnabled) add("AI Dub ON (${dub.activeProvider.ifBlank { s.ytDubProvider }})")
            if (s.ytCutEnabled) add("Cut ON")
        }.joinToString(" · ")

        val openIntent = PendingIntent.getActivity(
            this, 10,
            Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_STUDIO
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun actionPi(action: String, code: Int) = PendingIntent.getService(
            this, code,
            Intent(this, StudioPlaybackService::class.java).apply { this.action = action },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_captions)
            .setContentTitle(title)
            .setContentText(status)
            .setContentIntent(openIntent)
            .setOngoing(st.isPlaying || st.userWantsPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(0, "-10s", actionPi(ACTION_REWIND, 11))
            .addAction(0, if (st.userWantsPlaying) "Pause" else "Play", actionPi(ACTION_TOGGLE_PLAY, 12))
            .addAction(0, "+10s", actionPi(ACTION_FORWARD, 13))
            .addAction(0, "Stop", actionPi(ACTION_STOP, 14))
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Video Dub Background Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Video Dub & AI voice streaming active in background"
                setShowBadge(false)
                setSound(null, null)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    companion object {
        private const val CHANNEL_ID = "voxlive_studio_playback"
        private const val NOTIF_ID = 4202
        const val ACTION_START = "com.voxlive.captions.studio.START"
        const val ACTION_TOGGLE_PLAY = "com.voxlive.captions.studio.TOGGLE"
        const val ACTION_REWIND = "com.voxlive.captions.studio.REWIND"
        const val ACTION_FORWARD = "com.voxlive.captions.studio.FORWARD"
        const val ACTION_STOP = "com.voxlive.captions.studio.STOP"
    }
}
