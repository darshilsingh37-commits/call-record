package com.example.wacallrecorder.ui

import android.app.Activity
import android.os.Bundle
import com.example.wacallrecorder.service.CallRecordingService

/**
 * Transparent trampoline activity so starting a microphone foreground service from a
 * Quick Settings tile or heads-up notification runs inside a user-initiated foreground context
 * on Android 14+.
 */
class RecordTriggerActivity : Activity() {
  private var handled = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
  }

  override fun onResume() {
    super.onResume()
    if (!handled) {
      handled = true
      val caller = intent?.getStringExtra(CallRecordingService.EXTRA_CALLER_NAME).orEmpty()
      val isManual = intent?.getBooleanExtra(CallRecordingService.EXTRA_IS_MANUAL, false) == true
      CallRecordingService.tryStartForeground(this, caller, isManual)
      finish()
    }
  }
}
