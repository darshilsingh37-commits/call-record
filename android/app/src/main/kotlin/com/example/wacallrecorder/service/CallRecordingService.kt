package com.example.wacallrecorder.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.wacallrecorder.MainActivity
import com.example.wacallrecorder.R
import com.example.wacallrecorder.audio.AudioRoutingHelper
import com.example.wacallrecorder.data.AppPreferences
import com.example.wacallrecorder.data.RecorderStateHolder
import com.example.wacallrecorder.data.RecordingRepository
import com.example.wacallrecorder.model.AudioSourceOption
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class CallRecordingService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var monitorJob: Job? = null

  private var mediaRecorder: MediaRecorder? = null
  private var currentTempFile: File? = null
  private var currentCallerLabel: String = ""
  private var recordingRepository: RecordingRepository? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private var isManualSession: Boolean = false

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    recordingRepository = RecordingRepository(this)
    ensureNotificationChannels()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        stopRecordingAndSelf()
        return START_NOT_STICKY
      }
      ACTION_START -> {
        val caller = intent.getStringExtra(EXTRA_CALLER_NAME).orEmpty()
        val manual = intent.getBooleanExtra(EXTRA_IS_MANUAL, false)
        startOrUpdateRecording(caller, manual)
        return START_STICKY
      }
      else -> {
        stopSelf()
        return START_NOT_STICKY
      }
    }
  }

  private fun startOrUpdateRecording(caller: String, manual: Boolean) {
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      RecorderStateHolder.update { it.copy(lastError = "Microphone permission is required.") }
      RecorderStateHolder.logEvent("Blocked: Missing Microphone permission")
      stopSelf()
      return
    }

    if (mediaRecorder != null) {
      if (caller.isNotBlank() && RecorderStateHolder.state.value.callerLabel.isBlank()) {
        currentCallerLabel = caller
        RecorderStateHolder.update { it.copy(callerLabel = caller) }
        updateNotification(caller)
      }
      return
    }

    isManualSession = manual
    currentCallerLabel = caller
    val notification = buildRecordingNotification(caller)
    try {
      startForeground(
        NOTIFICATION_ID_RECORDING,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
      )
    } catch (_: Exception) {
      postTapToRecordPrompt(this, caller)
      RecorderStateHolder.update {
        it.copy(
          isRecording = false,
          lastError = "Android 14+ blocked silent mic start — tap the notification or Quick Tile.",
        )
      }
      RecorderStateHolder.logEvent("FGS mic blocked in background -> posted tap prompt")
      stopSelf()
      return
    }

    val prefs = AppPreferences(this)
    val preferred = prefs.getAudioSourceSync()
    val samsungMode = prefs.isSamsungModeEnabledSync()
    val candidates =
      if (samsungMode) {
        listOf(
          preferred,
          AudioSourceOption.CAMCORDER,
          AudioSourceOption.VOICE_RECOGNITION,
          AudioSourceOption.MIC,
        ).distinct()
      } else {
        listOf(preferred, AudioSourceOption.VOICE_RECOGNITION, AudioSourceOption.MIC).distinct()
      }

    val repo = recordingRepository ?: RecordingRepository(this)
    val tempFile = repo.createTempRecordingFile()

    var startedOption: AudioSourceOption? = null
    var lastException: Exception? = null

    for (option in candidates) {
      try {
        val recorder = createConfiguredRecorder(option.androidSource, tempFile)
        recorder.prepare()
        recorder.start()
        mediaRecorder = recorder
        currentTempFile = tempFile
        startedOption = option
        break
      } catch (e: Exception) {
        lastException = e
        runCatching { tempFile.delete() }
      }
    }

    if (startedOption == null) {
      RecorderStateHolder.update {
        it.copy(
          isRecording = false,
          lastError = "Mic busy or blocked by system: ${lastException?.message ?: "unknown error"}",
        )
      }
      RecorderStateHolder.logEvent("Mic start failed: ${lastException?.message}")
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return
    }

    acquireWakeLock()
    clearPendingPromptNotification()

    val now = System.currentTimeMillis()
    val displayCaller = caller.ifBlank { if (manual) "Manual Recording" else "Active Call" }
    RecorderStateHolder.update {
      it.copy(
        isRecording = true,
        callerLabel = displayCaller,
        startedAtMs = now,
        activeSourceLabel = startedOption.label,
        isSpeakerphoneActive = AudioRoutingHelper.isSpeakerphoneActive(this),
        isInCommunicationMode = AudioRoutingHelper.isCallAudioActive(this),
        lastError = null,
      )
    }
    RecorderStateHolder.logEvent("Recording started ($displayCaller via ${startedOption.id})")

    startRoutingMonitor()
  }

  private fun createConfiguredRecorder(audioSource: Int, outputFile: File): MediaRecorder {
    val recorder =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(this)
      } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
      }
    return recorder.apply {
      setAudioSource(audioSource)
      setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
      setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
      setAudioEncodingBitRate(128_000)
      setAudioSamplingRate(44_100)
      setOutputFile(outputFile.absolutePath)
    }
  }

  private fun startRoutingMonitor() {
    monitorJob?.cancel()
    monitorJob =
      serviceScope.launch {
        var nonCallSeconds = 0
        while (isActive && mediaRecorder != null) {
          val inCall = AudioRoutingHelper.isCallAudioActive(this@CallRecordingService)
          val speaker = AudioRoutingHelper.isSpeakerphoneActive(this@CallRecordingService)
          RecorderStateHolder.update {
            it.copy(isInCommunicationMode = inCall, isSpeakerphoneActive = speaker)
          }

          if (!isManualSession) {
            if (!inCall) {
              nonCallSeconds++
              if (nonCallSeconds >= 4) {
                RecorderStateHolder.logEvent("Call audio ended -> saving file")
                stopRecordingAndSelf()
                break
              }
            } else {
              nonCallSeconds = 0
            }
          }
          delay(1000L)
        }
      }
  }

  private fun stopRecordingAndSelf() {
    monitorJob?.cancel()
    monitorJob = null

    val recorder = mediaRecorder
    mediaRecorder = null
    val tempFile = currentTempFile
    currentTempFile = null
    val callerLabel = currentCallerLabel
    currentCallerLabel = ""

    var valid = false
    if (recorder != null) {
      try {
        recorder.stop()
        valid = true
      } catch (_: Exception) {
        valid = false
      } finally {
        runCatching { recorder.reset() }
        runCatching { recorder.release() }
      }
    }

    releaseWakeLock()
    RecorderStateHolder.update {
      it.copy(
        isRecording = false,
        callerLabel = "",
        startedAtMs = 0L,
        activeSourceLabel = "",
      )
    }

    val repo = recordingRepository ?: RecordingRepository(this)
    val customFolderUri = AppPreferences(this).getCustomFolderUriSync()
    if (tempFile != null) {
      if (valid) {
        val saved = repo.exportTempRecording(tempFile, callerLabel, customFolderUri)
        if (saved != null) {
          RecorderStateHolder.logEvent("Saved recording to storage")
        } else {
          RecorderStateHolder.logEvent("Export failed or recording too short")
        }
      } else {
        runCatching { tempFile.delete() }
      }
    }
    RecorderStateHolder.notifyRecordingsChanged()

    stopForeground(STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun buildRecordingNotification(caller: String): Notification {
    val openAppIntent =
      PendingIntent.getActivity(
        this,
        10,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val stopIntent =
      PendingIntent.getService(
        this,
        11,
        Intent(this, CallRecordingService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val title = if (caller.isBlank()) "Recording audio" else "Recording: $caller"
    val speaker = AudioRoutingHelper.isSpeakerphoneActive(this)
    val subtitle =
      if (speaker) "Speakerphone active • made by darshil"
      else "Mic active (Speakerphone recommended) • made by darshil"

    return NotificationCompat.Builder(this, CHANNEL_RECORDING)
      .setSmallIcon(R.drawable.ic_tile_mic)
      .setContentTitle(title)
      .setContentText(subtitle)
      .setOngoing(true)
      .setSilent(true)
      .setContentIntent(openAppIntent)
      .addAction(0, "Stop", stopIntent)
      .build()
  }

  private fun updateNotification(caller: String) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    nm.notify(NOTIFICATION_ID_RECORDING, buildRecordingNotification(caller))
  }

  private fun clearPendingPromptNotification() {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    nm.cancel(NOTIFICATION_ID_PROMPT)
  }

  private fun ensureNotificationChannels() {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (nm.getNotificationChannel(CHANNEL_RECORDING) == null) {
      nm.createNotificationChannel(
        NotificationChannel(
          CHANNEL_RECORDING,
          "Active Call Recording",
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = "Silent ongoing indicator while recording a call"
          setSound(null, null)
        }
      )
    }
    if (nm.getNotificationChannel(CHANNEL_PROMPT) == null) {
      nm.createNotificationChannel(
        NotificationChannel(
          CHANNEL_PROMPT,
          "Tap-to-Record Call Prompt",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Shown when Android 14+ requires a tap to start mic recording"
        }
      )
    }
  }

  private fun acquireWakeLock() {
    if (wakeLock?.isHeld == true) return
    val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
    wakeLock =
      pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CallRecord::RecordingWakeLock").apply {
        acquire(4 * 60 * 60 * 1000L)
      }
  }

  private fun releaseWakeLock() {
    val wl = wakeLock
    wakeLock = null
    if (wl?.isHeld == true) {
      runCatching { wl.release() }
    }
  }

  override fun onDestroy() {
    super.onDestroy()
    serviceScope.cancel()
    releaseWakeLock()
  }

  companion object {
    const val ACTION_START = "com.example.wacallrecorder.ACTION_START"
    const val ACTION_STOP = "com.example.wacallrecorder.ACTION_STOP"
    const val EXTRA_CALLER_NAME = "extra_caller_name"
    const val EXTRA_IS_MANUAL = "extra_is_manual"

    const val CHANNEL_RECORDING = "wa_recording_active"
    const val CHANNEL_PROMPT = "wa_recording_prompt"
    const val NOTIFICATION_ID_RECORDING = 1001
    const val NOTIFICATION_ID_PROMPT = 1002

    fun startIntent(context: Context, callerName: String, isManual: Boolean): Intent =
      Intent(context, CallRecordingService::class.java).apply {
        action = ACTION_START
        putExtra(EXTRA_CALLER_NAME, callerName)
        putExtra(EXTRA_IS_MANUAL, isManual)
      }

    fun stopIntent(context: Context): Intent =
      Intent(context, CallRecordingService::class.java).apply { action = ACTION_STOP }

    fun tryStartForeground(context: Context, callerName: String, isManual: Boolean): Boolean {
      return try {
        ContextCompat.startForegroundService(context, startIntent(context, callerName, isManual))
        true
      } catch (_: Exception) {
        false
      }
    }

    fun postTapToRecordPrompt(context: Context, callerName: String) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (nm.getNotificationChannel(CHANNEL_PROMPT) == null) {
        nm.createNotificationChannel(
          NotificationChannel(
            CHANNEL_PROMPT,
            "Tap-to-Record Call Prompt",
            NotificationManager.IMPORTANCE_HIGH,
          )
        )
      }
      val triggerIntent =
        Intent(context, com.example.wacallrecorder.ui.RecordTriggerActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_CALLER_NAME, callerName)
          putExtra(EXTRA_IS_MANUAL, false)
        }
      val pendingIntent =
        PendingIntent.getActivity(
          context,
          20,
          triggerIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      val label = if (callerName.isBlank()) "Call detected" else "Call: $callerName"
      val notification =
        NotificationCompat.Builder(context, CHANNEL_PROMPT)
          .setSmallIcon(R.drawable.ic_tile_mic)
          .setContentTitle(label)
          .setContentText("Tap to start recording • made by darshil")
          .setPriority(NotificationCompat.PRIORITY_HIGH)
          .setAutoCancel(true)
          .setContentIntent(pendingIntent)
          .build()
      nm.notify(NOTIFICATION_ID_PROMPT, notification)
    }
  }
}
