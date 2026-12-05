package com.example.wacallrecorder.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

object AudioRoutingHelper {
  fun isCallAudioActive(context: Context): Boolean {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    return audioManager.mode == AudioManager.MODE_IN_COMMUNICATION ||
      audioManager.mode == AudioManager.MODE_IN_CALL
  }

  @Suppress("DEPRECATION")
  fun isSpeakerphoneActive(context: Context): Boolean {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      audioManager.communicationDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
    } else {
      audioManager.isSpeakerphoneOn
    }
  }
}
