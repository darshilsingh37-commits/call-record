package com.example.wacallrecorder.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import com.example.wacallrecorder.data.AppPreferences
import com.example.wacallrecorder.data.RecorderStateHolder

class PhoneStateReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context?, intent: Intent?) {
    if (context == null || intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

    val prefs = AppPreferences(context)
    if (!prefs.isAutoRecordEnabledSync() || !prefs.isAllAppsAndPhoneEnabledSync()) return

    val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
    when (state) {
      TelephonyManager.EXTRA_STATE_OFFHOOK -> {
        if (!RecorderStateHolder.state.value.isRecording) {
          val started =
            CallRecordingService.tryStartForeground(context, "Phone Call", isManual = false)
          if (!started) {
            CallRecordingService.postTapToRecordPrompt(context, "Phone Call")
          }
        }
      }
      TelephonyManager.EXTRA_STATE_IDLE -> {
        if (RecorderStateHolder.state.value.isRecording) {
          runCatching { context.startService(CallRecordingService.stopIntent(context)) }
        }
      }
    }
  }
}
