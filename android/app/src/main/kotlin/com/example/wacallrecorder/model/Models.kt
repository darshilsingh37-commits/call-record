package com.example.wacallrecorder.model

import android.media.MediaRecorder

enum class AudioSourceOption(
  val id: String,
  val label: String,
  val subtitle: String,
  val androidSource: Int,
) {
  CAMCORDER(
    id = "camcorder",
    label = "Samsung Dual-Mic (Camcorder)",
    subtitle = "High-sensitivity mic array; best for capturing speakerphone on Galaxy S23.",
    androidSource = MediaRecorder.AudioSource.CAMCORDER,
  ),
  VOICE_RECOGNITION(
    id = "voice_recognition",
    label = "Voice Recognition (Balanced)",
    subtitle = "Balanced mic sensitivity across Android 11+ phones.",
    androidSource = MediaRecorder.AudioSource.VOICE_RECOGNITION,
  ),
  MIC(
    id = "mic",
    label = "Standard Microphone",
    subtitle = "Default device microphone input.",
    androidSource = MediaRecorder.AudioSource.MIC,
  ),
  UNPROCESSED(
    id = "unprocessed",
    label = "Unprocessed (Raw Mic)",
    subtitle = "Minimal AGC/noise suppression; good if audio sounds clipped.",
    androidSource = MediaRecorder.AudioSource.UNPROCESSED,
  ),
  VOICE_COMMUNICATION(
    id = "voice_communication",
    label = "Voice Communication",
    subtitle = "Echo-cancelled voice input (prioritizes your voice).",
    androidSource = MediaRecorder.AudioSource.VOICE_COMMUNICATION,
  );

  companion object {
    fun fromId(id: String?): AudioSourceOption =
      entries.firstOrNull { it.id == id } ?: VOICE_RECOGNITION
  }
}

data class RecordingItem(
  val uriString: String,
  val fileName: String,
  val displayName: String,
  val createdAtMs: Long,
  val durationMs: Long,
  val sizeBytes: Long,
  val isTreeDocument: Boolean,
)

data class RecorderRuntimeState(
  val isRecording: Boolean = false,
  val callerLabel: String = "",
  val startedAtMs: Long = 0L,
  val activeSourceLabel: String = "",
  val isSpeakerphoneActive: Boolean = false,
  val isInCommunicationMode: Boolean = false,
  val lastError: String? = null,
  val recentEvents: List<String> = emptyList(),
)

data class SetupStatus(
  val hasMicPermission: Boolean = false,
  val hasPhonePermission: Boolean = false,
  val hasNotificationPermission: Boolean = false,
  val hasNotificationListener: Boolean = false,
  val hasAccessibilityHelper: Boolean = false,
  val isIgnoringBatteryOptimizations: Boolean = false,
) {
  val isMinimumReady: Boolean
    get() = hasMicPermission && hasNotificationPermission && hasNotificationListener

  val completedCount: Int
    get() =
      listOf(
        hasMicPermission,
        hasPhonePermission,
        hasNotificationPermission,
        hasNotificationListener,
        hasAccessibilityHelper,
        isIgnoringBatteryOptimizations,
      ).count { it }
}
