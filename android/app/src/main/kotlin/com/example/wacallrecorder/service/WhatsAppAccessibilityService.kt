package com.example.wacallrecorder.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.wacallrecorder.audio.AudioRoutingHelper
import com.example.wacallrecorder.data.AppPreferences
import com.example.wacallrecorder.data.RecorderStateHolder
import com.example.wacallrecorder.ui.RecordTriggerActivity

/**
 * Lightweight Accessibility helper that reacts only to call audio windows without reading
 * screen text or keystrokes. When enabled, it also bridges Android 14+ foreground-start
 * eligibility cleanly via RecordTriggerActivity.
 */
class WhatsAppAccessibilityService : AccessibilityService() {
  private var lastTriggerMs: Long = 0L

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null) return
    val pkg = event.packageName?.toString() ?: return
    val prefs = AppPreferences(this)
    if (!prefs.isAutoRecordEnabledSync()) return

    val allowedPkg = prefs.isAllAppsAndPhoneEnabledSync() || pkg in CallDetectionUtils.WHATSAPP_PACKAGES
    if (!allowedPkg || RecorderStateHolder.state.value.isRecording) return

    val now = System.currentTimeMillis()
    if (now - lastTriggerMs < 4000L) return

    if (AudioRoutingHelper.isCallAudioActive(this)) {
      lastTriggerMs = now
      val label = if (pkg in CallDetectionUtils.WHATSAPP_PACKAGES) "WhatsApp Call" else "Call"
      RecorderStateHolder.logEvent("Accessibility detected call ($label)")

      // Launch RecordTriggerActivity so foreground microphone start has valid visible context on Android 14+.
      val triggerIntent =
        Intent(this, RecordTriggerActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(CallRecordingService.EXTRA_CALLER_NAME, label)
          putExtra(CallRecordingService.EXTRA_IS_MANUAL, false)
        }
      val launched = runCatching { startActivity(triggerIntent) }.isSuccess
      if (!launched) {
        val started = CallRecordingService.tryStartForeground(this, label, isManual = false)
        if (!started) {
          CallRecordingService.postTapToRecordPrompt(this, label)
        }
      }
    }
  }

  override fun onInterrupt() = Unit
}
