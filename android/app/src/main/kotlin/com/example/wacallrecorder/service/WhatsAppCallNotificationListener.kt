package com.example.wacallrecorder.service

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.wacallrecorder.audio.AudioRoutingHelper
import com.example.wacallrecorder.data.AppPreferences
import com.example.wacallrecorder.data.RecorderStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class WhatsAppCallNotificationListener : NotificationListenerService() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var activeCallPollJob: Job? = null
  private var activeCallKey: String? = null
  private var lastKnownCaller: String = ""

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (sbn == null) return
    val prefs = AppPreferences(this)
    val allAppsEnabled = prefs.isAllAppsAndPhoneEnabledSync()

    val notification = sbn.notification ?: return
    val extras = notification.extras
    val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
    val actionTitles = notification.actions?.mapNotNull { it.title?.toString() }.orEmpty()
    val usesChronometer = extras?.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false) == true

    val parsed =
      CallDetectionUtils.classifyNotification(
        packageName = sbn.packageName,
        category = notification.category,
        isOngoing = sbn.isOngoing,
        usesChronometer = usesChronometer,
        title = title,
        text = text,
        actionTitles = actionTitles,
        allAppsEnabled = allAppsEnabled,
      )

    if (parsed.signal == WhatsAppCallSignal.NONE) return

    activeCallKey = sbn.key
    val formattedLabel =
      listOf(parsed.appLabel, parsed.callerName).filter { it.isNotBlank() }.joinToString(" - ")
    if (formattedLabel.isNotBlank()) {
      lastKnownCaller = formattedLabel
    }

    if (!prefs.isAutoRecordEnabledSync()) return

    if (parsed.signal == WhatsAppCallSignal.ACTIVE_ONGOING || AudioRoutingHelper.isCallAudioActive(this)) {
      triggerStartRecording(lastKnownCaller)
    } else {
      waitForAnsweredCall()
    }
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    if (sbn == null) return
    val prefs = AppPreferences(this)
    val allAppsEnabled = prefs.isAllAppsAndPhoneEnabledSync()

    if (sbn.key == activeCallKey || !hasAnyActiveCallNotification(allAppsEnabled)) {
      activeCallKey = null
      activeCallPollJob?.cancel()
      activeCallPollJob = null
      lastKnownCaller = ""

      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      nm?.cancel(CallRecordingService.NOTIFICATION_ID_PROMPT)

      if (RecorderStateHolder.state.value.isRecording && !AudioRoutingHelper.isCallAudioActive(this)) {
        runCatching { startService(CallRecordingService.stopIntent(this)) }
      }
    }
  }

  private fun waitForAnsweredCall() {
    if (activeCallPollJob?.isActive == true) return
    activeCallPollJob =
      scope.launch {
        repeat(45) {
          if (!isActive || activeCallKey == null) return@launch
          if (AudioRoutingHelper.isCallAudioActive(this@WhatsAppCallNotificationListener)) {
            if (AppPreferences(this@WhatsAppCallNotificationListener).isAutoRecordEnabledSync()) {
              triggerStartRecording(lastKnownCaller)
            }
            return@launch
          }
          delay(1000L)
        }
      }
  }

  private fun hasAnyActiveCallNotification(allAppsEnabled: Boolean): Boolean {
    val active = runCatching { activeNotifications }.getOrNull() ?: return false
    return active.any { sbn ->
      val n = sbn.notification ?: return@any false
      val extras = n.extras
      val parsed =
        CallDetectionUtils.classifyNotification(
          packageName = sbn.packageName,
          category = n.category,
          isOngoing = sbn.isOngoing,
          usesChronometer = extras?.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false) == true,
          title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
          text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
          actionTitles = n.actions?.mapNotNull { it.title?.toString() }.orEmpty(),
          allAppsEnabled = allAppsEnabled,
        )
      parsed.signal != WhatsAppCallSignal.NONE
    }
  }

  private fun triggerStartRecording(callerName: String) {
    if (RecorderStateHolder.state.value.isRecording) return
    RecorderStateHolder.logEvent("Notification detected: ${callerName.ifBlank { "Call" }}")
    val started = CallRecordingService.tryStartForeground(this, callerName, isManual = false)
    if (!started) {
      CallRecordingService.postTapToRecordPrompt(this, callerName)
    }
  }

  override fun onDestroy() {
    super.onDestroy()
    scope.cancel()
  }
}
