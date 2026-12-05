package com.example.wacallrecorder.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

object AudioRoutingHelper {
  fun isCallAudioActive(context: Context): Boolean {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    val mode = audioManager.mode
    if (
      mode == AudioManager.MODE_IN_COMMUNICATION ||
        mode == AudioManager.MODE_IN_CALL ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          (mode == AudioManager.MODE_COMMUNICATION_REDIRECT || mode == AudioManager.MODE_CALL_REDIRECT))
    ) {
      return true
    }

    // Fallback: inspect active playback configurations for VoIP streams (e.g., One UI / WhatsApp).
    return runCatching {
      audioManager.activePlaybackConfigurations.any { config ->
        val usage = config.audioAttributes.usage
        usage == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
          usage == AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING
      }
    }.getOrDefault(false)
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
