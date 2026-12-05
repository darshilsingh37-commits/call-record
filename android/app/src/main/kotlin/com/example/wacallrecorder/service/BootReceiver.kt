package com.example.wacallrecorder.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.quicksettings.TileService

class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context?, intent: Intent?) {
    if (context == null) return
    val action = intent?.action ?: return
    if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
      runCatching {
        NotificationListenerService.requestRebind(
          ComponentName(context, WhatsAppCallNotificationListener::class.java)
        )
      }
      runCatching {
        TileService.requestListeningState(
          context,
          ComponentName(context, RecorderTileService::class.java),
        )
      }
    }
  }
}
