package com.example.wacallrecorder.data

import android.content.Context
import android.os.Build
import com.example.wacallrecorder.model.AudioSourceOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppPreferences(context: Context) {
  private val prefs =
    context.applicationContext.getSharedPreferences("wa_call_recorder_prefs", Context.MODE_PRIVATE)

  private val isSamsungDevice: Boolean =
    Build.MANUFACTURER.equals("samsung", ignoreCase = true)

  private val _autoRecordEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_RECORD, true))
  val autoRecordEnabled: StateFlow<Boolean> = _autoRecordEnabled.asStateFlow()

  private val _allAppsAndPhoneEnabled =
    MutableStateFlow(prefs.getBoolean(KEY_ALL_APPS_AND_PHONE, true))
  val allAppsAndPhoneEnabled: StateFlow<Boolean> = _allAppsAndPhoneEnabled.asStateFlow()

  private val _samsungModeEnabled =
    MutableStateFlow(prefs.getBoolean(KEY_SAMSUNG_MODE, isSamsungDevice))
  val samsungModeEnabled: StateFlow<Boolean> = _samsungModeEnabled.asStateFlow()

  private val _audioSource =
    MutableStateFlow(
      AudioSourceOption.fromId(
        prefs.getString(
          KEY_AUDIO_SOURCE,
          if (isSamsungDevice) AudioSourceOption.CAMCORDER.id else AudioSourceOption.VOICE_RECOGNITION.id,
        )
      )
    )
  val audioSource: StateFlow<AudioSourceOption> = _audioSource.asStateFlow()

  private val _customFolderUri = MutableStateFlow(prefs.getString(KEY_CUSTOM_FOLDER_URI, null))
  val customFolderUri: StateFlow<String?> = _customFolderUri.asStateFlow()

  private val _customFolderLabel =
    MutableStateFlow(prefs.getString(KEY_CUSTOM_FOLDER_LABEL, null))
  val customFolderLabel: StateFlow<String?> = _customFolderLabel.asStateFlow()

  private val _limitBannerDismissed =
    MutableStateFlow(prefs.getBoolean(KEY_LIMIT_BANNER_DISMISSED, false))
  val limitBannerDismissed: StateFlow<Boolean> = _limitBannerDismissed.asStateFlow()

  fun setAutoRecordEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_AUTO_RECORD, enabled).apply()
    _autoRecordEnabled.value = enabled
  }

  fun setAllAppsAndPhoneEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_ALL_APPS_AND_PHONE, enabled).apply()
    _allAppsAndPhoneEnabled.value = enabled
  }

  fun setSamsungModeEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_SAMSUNG_MODE, enabled).apply()
    _samsungModeEnabled.value = enabled
  }

  fun setAudioSource(option: AudioSourceOption) {
    prefs.edit().putString(KEY_AUDIO_SOURCE, option.id).apply()
    _audioSource.value = option
  }

  fun setCustomFolder(uriString: String?, label: String?) {
    prefs.edit()
      .putString(KEY_CUSTOM_FOLDER_URI, uriString)
      .putString(KEY_CUSTOM_FOLDER_LABEL, label)
      .apply()
    _customFolderUri.value = uriString
    _customFolderLabel.value = label
  }

  fun dismissLimitBanner() {
    prefs.edit().putBoolean(KEY_LIMIT_BANNER_DISMISSED, true).apply()
    _limitBannerDismissed.value = true
  }

  fun isAutoRecordEnabledSync(): Boolean = prefs.getBoolean(KEY_AUTO_RECORD, true)

  fun isAllAppsAndPhoneEnabledSync(): Boolean = prefs.getBoolean(KEY_ALL_APPS_AND_PHONE, true)

  fun isSamsungModeEnabledSync(): Boolean = prefs.getBoolean(KEY_SAMSUNG_MODE, isSamsungDevice)

  fun getAudioSourceSync(): AudioSourceOption =
    AudioSourceOption.fromId(
      prefs.getString(
        KEY_AUDIO_SOURCE,
        if (isSamsungDevice) AudioSourceOption.CAMCORDER.id else AudioSourceOption.VOICE_RECOGNITION.id,
      )
    )

  fun getCustomFolderUriSync(): String? = prefs.getString(KEY_CUSTOM_FOLDER_URI, null)

  private companion object {
    const val KEY_AUTO_RECORD = "auto_record_enabled"
    const val KEY_ALL_APPS_AND_PHONE = "all_apps_and_phone_enabled"
    const val KEY_SAMSUNG_MODE = "samsung_mode_enabled"
    const val KEY_AUDIO_SOURCE = "audio_source_id"
    const val KEY_CUSTOM_FOLDER_URI = "custom_folder_uri"
    const val KEY_CUSTOM_FOLDER_LABEL = "custom_folder_label"
    const val KEY_LIMIT_BANNER_DISMISSED = "limit_banner_dismissed"
  }
}
