package com.example.wacallrecorder.ui.main

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.wacallrecorder.data.AppPreferences
import com.example.wacallrecorder.data.RecorderStateHolder
import com.example.wacallrecorder.data.RecordingRepository
import com.example.wacallrecorder.model.AudioSourceOption
import com.example.wacallrecorder.model.RecorderRuntimeState
import com.example.wacallrecorder.model.RecordingItem
import com.example.wacallrecorder.model.SetupStatus
import com.example.wacallrecorder.player.AudioPlayerController
import com.example.wacallrecorder.player.PlaybackState
import com.example.wacallrecorder.service.CallRecordingService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainScreenViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application
  private val preferences = AppPreferences(app)
  private val repository = RecordingRepository(app)
  private val player = AudioPlayerController(app, viewModelScope)

  val runtimeState: StateFlow<RecorderRuntimeState> = RecorderStateHolder.state
  val autoRecordEnabled: StateFlow<Boolean> = preferences.autoRecordEnabled
  val allAppsAndPhoneEnabled: StateFlow<Boolean> = preferences.allAppsAndPhoneEnabled
  val samsungModeEnabled: StateFlow<Boolean> = preferences.samsungModeEnabled
  val selectedAudioSource: StateFlow<AudioSourceOption> = preferences.audioSource
  val customFolderUri: StateFlow<String?> = preferences.customFolderUri
  val customFolderLabel: StateFlow<String?> = preferences.customFolderLabel
  val limitBannerDismissed: StateFlow<Boolean> = preferences.limitBannerDismissed
  val playbackState: StateFlow<PlaybackState> = player.state

  private val _recordings = MutableStateFlow<List<RecordingItem>>(emptyList())
  val recordings: StateFlow<List<RecordingItem>> = _recordings.asStateFlow()

  private val _setupStatus = MutableStateFlow(SetupChecker.inspect(app))
  val setupStatus: StateFlow<SetupStatus> = _setupStatus.asStateFlow()

  private val _elapsedSeconds = MutableStateFlow(0L)
  val elapsedSeconds: StateFlow<Long> = _elapsedSeconds.asStateFlow()

  init {
    refreshRecordings()
    viewModelScope.launch {
      RecorderStateHolder.recordingsVersion.collect { refreshRecordings() }
    }
    viewModelScope.launch {
      while (isActive) {
        val state = runtimeState.value
        _elapsedSeconds.value =
          if (state.isRecording && state.startedAtMs > 0L) {
            ((System.currentTimeMillis() - state.startedAtMs) / 1000L).coerceAtLeast(0L)
          } else {
            0L
          }
        delay(500L)
      }
    }
  }

  fun refreshSetupStatus() {
    _setupStatus.value = SetupChecker.inspect(app)
  }

  fun refreshRecordings() {
    viewModelScope.launch {
      _recordings.value = repository.loadRecordings(preferences.getCustomFolderUriSync())
    }
  }

  fun setAutoRecordEnabled(enabled: Boolean) {
    preferences.setAutoRecordEnabled(enabled)
  }

  fun setAllAppsAndPhoneEnabled(enabled: Boolean) {
    preferences.setAllAppsAndPhoneEnabled(enabled)
  }

  fun setSamsungModeEnabled(enabled: Boolean) {
    preferences.setSamsungModeEnabled(enabled)
    if (enabled) {
      preferences.setAudioSource(AudioSourceOption.CAMCORDER)
    }
  }

  fun setAudioSource(option: AudioSourceOption) {
    preferences.setAudioSource(option)
  }

  fun setCustomSaveFolder(uri: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching { app.contentResolver.takePersistableUriPermission(uri, flags) }
    val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
    val friendlyLabel = docId?.substringAfter(':', docId)?.ifBlank { uri.lastPathSegment } ?: "Custom Folder"
    preferences.setCustomFolder(uri.toString(), friendlyLabel)
    refreshRecordings()
  }

  fun resetSaveFolderToDefault() {
    preferences.setCustomFolder(null, null)
    refreshRecordings()
  }

  fun dismissLimitBanner() {
    preferences.dismissLimitBanner()
  }

  fun toggleManualRecording() {
    if (runtimeState.value.isRecording) {
      app.startService(CallRecordingService.stopIntent(app))
    } else {
      CallRecordingService.tryStartForeground(app, "Manual Recording", isManual = true)
    }
  }

  fun togglePlayback(item: RecordingItem) {
    player.togglePlay(item.uriString)
  }

  fun seekPlayback(positionMs: Int) {
    player.seekTo(positionMs)
  }

  fun renameRecording(item: RecordingItem, newName: String) {
    viewModelScope.launch {
      if (player.state.value.playingUriString == item.uriString) {
        player.stop()
      }
      repository.renameRecording(item, newName)
    }
  }

  fun deleteRecording(item: RecordingItem) {
    viewModelScope.launch {
      if (player.state.value.playingUriString == item.uriString) {
        player.stop()
      }
      repository.deleteRecording(item)
    }
  }

  fun createShareIntent(item: RecordingItem): Intent {
    val uri = Uri.parse(item.uriString)
    return Intent(Intent.ACTION_SEND).apply {
      type = "audio/mp4"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, item.displayName)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }

  override fun onCleared() {
    super.onCleared()
    player.stop()
  }
}
