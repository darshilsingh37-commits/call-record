package com.example.wacallrecorder.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.example.wacallrecorder.audio.AudioRoutingHelper
import com.example.wacallrecorder.data.AppPreferences
import com.example.wacallrecorder.data.RecorderStateHolder

/**
 * Lightweight Accessibility helper that reacts only to call audio windows without reading
 * screen text or keystrokes.
 */
class WhatsAppAccessibilityService : AccessibilityService() {
  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null) return
    val pkg = event.packageName?.toString() ?: return
    val prefs = AppPreferences(this)
    if (!prefs.isAutoRecordEnabledSync()) return

    val allowedPkg = prefs.isAllAppsAndPhoneEnabledSync() || pkg in CallDetectionUtils.WHATSAPP_PACKAGES
    if (!allowedPkg || RecorderStateHolder.state.value.isRecording) return

    if (AudioRoutingHelper.isCallAudioActive(this)) {
      val label = if (pkg in CallDetectionUtils.WHATSAPP_PACKAGES) "WhatsApp Call" else "VoIP Call"
      val started = CallRecordingService.tryStartForeground(this, label, isManual = false)
      if (!started) {
        CallRecordingService.postTapToRecordPrompt(this, label)
      }
    }
  }

  override fun onInterrupt() = Unit
}
