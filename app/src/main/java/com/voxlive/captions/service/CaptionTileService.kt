package com.voxlive.captions.service

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.voxlive.captions.MainActivity
import com.voxlive.captions.VoxLiveApp
import com.voxlive.captions.data.model.CaptureStatus

class CaptionTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val app = application as VoxLiveApp
        val status = app.runtimeState.value.status
        if (status == CaptureStatus.LISTENING || status == CaptureStatus.STARTING) {
            CaptionForegroundService.sendAction(this, CaptionForegroundService.ACTION_STOP)
        } else {
            // Open MainActivity to guarantee mic/notification/overlay permission compliance
            val intent = Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_QUICK_START
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = android.app.PendingIntent.getActivity(
                    this,
                    100,
                    intent,
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
        syncTileState()
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val app = application as VoxLiveApp
        val active = app.runtimeState.value.status == CaptureStatus.LISTENING ||
            app.runtimeState.value.status == CaptureStatus.STARTING
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val s = app.currentSettings.value
            tile.subtitle = if (active) "${s.sourceLang.uppercase()}→${s.targetLang.uppercase()}" else "Tap to start"
        }
        tile.updateTile()
    }
}
