package com.example.wacallrecorder.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.wacallrecorder.data.RecorderStateHolder
import com.example.wacallrecorder.ui.RecordTriggerActivity

class RecorderTileService : TileService() {
  override fun onStartListening() {
    super.onStartListening()
    updateTileState()
  }

  override fun onClick() {
    super.onClick()
    if (RecorderStateHolder.state.value.isRecording) {
      runCatching { startService(CallRecordingService.stopIntent(this)) }
      updateTileState(forceState = Tile.STATE_INACTIVE)
      return
    }

    val triggerIntent =
      Intent(this, RecordTriggerActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(CallRecordingService.EXTRA_CALLER_NAME, "Quick Tile Recording")
        putExtra(CallRecordingService.EXTRA_IS_MANUAL, true)
      }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val pendingIntent =
        PendingIntent.getActivity(
          this,
          30,
          triggerIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      startActivityAndCollapse(pendingIntent)
    } else {
      @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
      startActivityAndCollapse(triggerIntent)
    }
  }

  private fun updateTileState(forceState: Int? = null) {
    val tile = qsTile ?: return
    val recording = RecorderStateHolder.state.value.isRecording
    tile.state = forceState ?: if (recording) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.label = if (recording) "Stop WA Rec" else "Record WA Call"
    tile.updateTile()
  }
}
