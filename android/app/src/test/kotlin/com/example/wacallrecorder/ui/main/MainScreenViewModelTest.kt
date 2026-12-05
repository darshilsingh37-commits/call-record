package com.example.wacallrecorder.ui.main

import android.app.Notification
import com.example.wacallrecorder.data.RecordingRepository
import com.example.wacallrecorder.model.AudioSourceOption
import com.example.wacallrecorder.service.CallDetectionUtils
import com.example.wacallrecorder.service.WhatsAppCallSignal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreenViewModelTest {
  @Test
  fun classifyNotification_ongoingWhatsAppCall_detectedAsActive() {
    val result =
      CallDetectionUtils.classifyNotification(
        packageName = "com.whatsapp",
        category = Notification.CATEGORY_CALL,
        isOngoing = true,
        usesChronometer = true,
        title = "Mom",
        text = "Ongoing voice call",
        actionTitles = listOf("Hang up", "Mute"),
        allAppsEnabled = false,
      )
    assertEquals(WhatsAppCallSignal.ACTIVE_ONGOING, result.signal)
    assertEquals("WhatsApp", result.appLabel)
    assertEquals("Mom", result.callerName)
  }

  @Test
  fun classifyNotification_discordAndMeet_respectedByAllAppsToggle() {
    val blockedWhenWhatsAppOnly =
      CallDetectionUtils.classifyNotification(
        packageName = "com.discord",
        category = Notification.CATEGORY_CALL,
        isOngoing = true,
        usesChronometer = true,
        title = "Voice Channel",
        text = "Voice connected",
        actionTitles = listOf("Disconnect", "Mute"),
        allAppsEnabled = false,
      )
    assertEquals(WhatsAppCallSignal.NONE, blockedWhenWhatsAppOnly.signal)

    val detectedWhenAllApps =
      CallDetectionUtils.classifyNotification(
        packageName = "com.discord",
        category = Notification.CATEGORY_CALL,
        isOngoing = true,
        usesChronometer = true,
        title = "Voice Channel",
        text = "Voice connected",
        actionTitles = listOf("Disconnect", "Mute"),
        allAppsEnabled = true,
      )
    assertEquals(WhatsAppCallSignal.ACTIVE_ONGOING, detectedWhenAllApps.signal)
    assertEquals("Discord", detectedWhenAllApps.appLabel)
  }

  @Test
  fun classifyNotification_missedCallOrMessage_ignored() {
    val missed =
      CallDetectionUtils.classifyNotification(
        packageName = "com.whatsapp",
        category = Notification.CATEGORY_CALL,
        isOngoing = false,
        usesChronometer = false,
        title = "Alex",
        text = "Missed voice call",
        actionTitles = emptyList(),
        allAppsEnabled = true,
      )
    assertEquals(WhatsAppCallSignal.NONE, missed.signal)
  }

  @Test
  fun buildFileName_includesMadeByDarshilWatermark() {
    val name = RecordingRepository.buildFileName("Discord - Squad")
    assertTrue(name.endsWith("_made_by_darshil.m4a"))
    assertTrue(name.startsWith("Discord_-_Squad_"))
  }

  @Test
  fun audioSourceOption_defaultsToVoiceRecognition() {
    assertEquals(AudioSourceOption.VOICE_RECOGNITION, AudioSourceOption.fromId("unknown"))
  }
}
