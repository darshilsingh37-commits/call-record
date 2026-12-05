package com.example.wacallrecorder.service

import android.app.Notification

enum class WhatsAppCallSignal {
  NONE,
  RINGING_OR_CONNECTING,
  ACTIVE_ONGOING,
}

data class ParsedCallNotification(
  val signal: WhatsAppCallSignal,
  val appLabel: String,
  val callerName: String,
)

object CallDetectionUtils {
  val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

  private val knownVoipPackages =
    mapOf(
      "com.whatsapp" to "WhatsApp",
      "com.whatsapp.w4b" to "WA Business",
      "com.samsung.android.incallui" to "Samsung Phone",
      "com.samsung.android.dialer" to "Samsung Phone",
      "com.google.android.dialer" to "Phone",
      "org.telegram.messenger" to "Telegram",
      "org.telegram.messenger.web" to "Telegram",
      "org.thunderdog.challegram" to "Telegram X",
      "com.discord" to "Discord",
      "us.zoom.videomeetings" to "Zoom",
      "com.google.android.apps.meetings" to "Google Meet",
      "com.google.android.apps.tachyon" to "Google Meet",
      "com.microsoft.teams" to "Teams",
      "org.thoughtcrime.securesms" to "Signal",
      "com.facebook.orca" to "Messenger",
      "com.instagram.android" to "Instagram",
    )

  private val activeCallHints =
    listOf(
      "ongoing voice call",
      "ongoing video call",
      "ongoing call",
      "whatsapp voice call",
      "whatsapp video call",
      "connected",
      "in call",
      "voice connected",
    )

  private val ringingHints =
    listOf("incoming voice call", "incoming video call", "incoming call", "ringing", "calling")

  private val callActionHints =
    listOf("hang up", "end call", "disconnect", "leave", "mute", "speaker", "answer", "decline")

  fun classifyNotification(
    packageName: String?,
    category: String?,
    isOngoing: Boolean,
    usesChronometer: Boolean,
    title: String?,
    text: String?,
    actionTitles: List<String>,
    allAppsEnabled: Boolean = true,
  ): ParsedCallNotification {
    if (packageName.isNullOrBlank() || !isOngoing) {
      return ParsedCallNotification(WhatsAppCallSignal.NONE, "", "")
    }

    val isWhatsApp = packageName in WHATSAPP_PACKAGES
    if (!allAppsEnabled && !isWhatsApp) {
      return ParsedCallNotification(WhatsAppCallSignal.NONE, "", "")
    }

    val combinedText = listOfNotNull(text).joinToString(" ").lowercase()
    val combinedActions = actionTitles.joinToString(" ").lowercase()
    val looksLikeCall =
      category == Notification.CATEGORY_CALL ||
        usesChronometer ||
        activeCallHints.any { combinedText.contains(it) } ||
        ringingHints.any { combinedText.contains(it) } ||
        callActionHints.any { combinedActions.contains(it) }

    if (!looksLikeCall) {
      return ParsedCallNotification(WhatsAppCallSignal.NONE, "", "")
    }

    val appLabel = knownVoipPackages[packageName] ?: packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    val cleanTitle = cleanCallerTitle(title, appLabel)
    val isRinging =
      !usesChronometer &&
        (ringingHints.any { combinedText.contains(it) } ||
          combinedActions.contains("answer") ||
          combinedActions.contains("decline"))

    val signal =
      if (isRinging) WhatsAppCallSignal.RINGING_OR_CONNECTING else WhatsAppCallSignal.ACTIVE_ONGOING
    return ParsedCallNotification(signal = signal, appLabel = appLabel, callerName = cleanTitle)
  }

  fun cleanCallerTitle(rawTitle: String?, appLabel: String = ""): String {
    val trimmed = rawTitle?.trim().orEmpty()
    if (
      trimmed.equals("WhatsApp", ignoreCase = true) ||
        trimmed.equals("WhatsApp Business", ignoreCase = true) ||
        (appLabel.isNotBlank() && trimmed.equals(appLabel, ignoreCase = true))
    ) {
      return ""
    }
    return trimmed
  }
}
