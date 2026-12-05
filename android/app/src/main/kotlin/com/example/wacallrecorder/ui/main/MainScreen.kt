package com.example.wacallrecorder.ui.main

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.wacallrecorder.R
import com.example.wacallrecorder.model.AudioSourceOption
import com.example.wacallrecorder.model.RecorderRuntimeState
import com.example.wacallrecorder.model.RecordingItem
import com.example.wacallrecorder.model.SetupStatus
import com.example.wacallrecorder.player.PlaybackState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
  modifier: Modifier = Modifier,
  viewModel: MainScreenViewModel = viewModel(),
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
  val autoRecordEnabled by viewModel.autoRecordEnabled.collectAsStateWithLifecycle()
  val allAppsAndPhoneEnabled by viewModel.allAppsAndPhoneEnabled.collectAsStateWithLifecycle()
  val samsungModeEnabled by viewModel.samsungModeEnabled.collectAsStateWithLifecycle()
  val selectedSource by viewModel.selectedAudioSource.collectAsStateWithLifecycle()
  val customFolderLabel by viewModel.customFolderLabel.collectAsStateWithLifecycle()
  val limitBannerDismissed by viewModel.limitBannerDismissed.collectAsStateWithLifecycle()
  val setupStatus by viewModel.setupStatus.collectAsStateWithLifecycle()
  val recordings by viewModel.recordings.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  val elapsedSeconds by viewModel.elapsedSeconds.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableIntStateOf(0) }
  var setupExpanded by remember(setupStatus.isMinimumReady) {
    mutableStateOf(!setupStatus.isMinimumReady)
  }
  var renameTarget by remember { mutableStateOf<RecordingItem?>(null) }
  var deleteTarget by remember { mutableStateOf<RecordingItem?>(null) }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSetupStatus()
        viewModel.refreshRecordings()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshSetupStatus()
    }
  val phonePermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshSetupStatus()
    }
  val notifPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
      viewModel.refreshSetupStatus()
    }
  val folderPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        viewModel.setCustomSaveFolder(uri)
      }
    }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      CenterAlignedTopAppBar(
        title = {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold)
            Text(
              if (samsungModeEnabled) "Samsung Mode • made by darshil" else "Android 11+ • made by darshil",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
      )
    },
    bottomBar = {
      NavigationBar {
        NavigationBarItem(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
          label = { Text("Home") },
        )
        NavigationBarItem(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          icon = {
            BadgedBox(
              badge = {
                if (recordings.isNotEmpty()) {
                  Badge { Text("${recordings.size}") }
                }
              }
            ) {
              Icon(Icons.AutoMirrored.Filled.LibraryBooks, contentDescription = "Recordings")
            }
          },
          label = { Text("Recordings") },
        )
        NavigationBarItem(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
          label = { Text("Settings") },
        )
      }
    },
  ) { innerPadding ->
    when (selectedTab) {
      0 ->
        HomeTab(
          padding = innerPadding,
          runtimeState = runtimeState,
          setupStatus = setupStatus,
          autoRecordEnabled = autoRecordEnabled,
          allAppsAndPhoneEnabled = allAppsAndPhoneEnabled,
          samsungModeEnabled = samsungModeEnabled,
          elapsedSeconds = elapsedSeconds,
          limitBannerDismissed = limitBannerDismissed,
          setupExpanded = setupExpanded,
          onToggleSetupExpand = { setupExpanded = !setupExpanded },
          onDismissLimitBanner = { viewModel.dismissLimitBanner() },
          onToggleManualRecord = {
            if (!setupStatus.hasMicPermission) {
              micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
              viewModel.toggleManualRecording()
            }
          },
          onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
          onRequestPhone = { phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
          onRequestNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          },
          onOpenNotificationListener = {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
          },
          onOpenAccessibility = {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
          },
          onRequestBatteryUnrestricted = { openBatteryUnrestrictedSettings(context) },
          onOpenAppInfo = { openAppInfoSettings(context) },
        )

      1 ->
        RecordingsTab(
          padding = innerPadding,
          recordings = recordings,
          playbackState = playbackState,
          saveFolderLabel = customFolderLabel ?: "Downloads/Call Record",
          onRefresh = { viewModel.refreshRecordings() },
          onTogglePlay = { viewModel.togglePlayback(it) },
          onSeek = { viewModel.seekPlayback(it) },
          onShare = {
            val shareIntent = viewModel.createShareIntent(it)
            context.startActivity(Intent.createChooser(shareIntent, "Share recording"))
          },
          onRename = { renameTarget = it },
          onDelete = { deleteTarget = it },
        )

      2 ->
        SettingsTab(
          padding = innerPadding,
          autoRecordEnabled = autoRecordEnabled,
          allAppsAndPhoneEnabled = allAppsAndPhoneEnabled,
          samsungModeEnabled = samsungModeEnabled,
          selectedSource = selectedSource,
          saveFolderLabel = customFolderLabel ?: "Downloads/Call Record (Default)",
          hasCustomFolder = customFolderLabel != null,
          onAutoRecordChanged = { viewModel.setAutoRecordEnabled(it) },
          onAllAppsChanged = { viewModel.setAllAppsAndPhoneEnabled(it) },
          onSamsungModeChanged = { viewModel.setSamsungModeEnabled(it) },
          onPickFolder = { folderPickerLauncher.launch(null) },
          onResetFolder = { viewModel.resetSaveFolderToDefault() },
          onSourceSelected = { viewModel.setAudioSource(it) },
          onOpenAppInfo = { openAppInfoSettings(context) },
          onRequestBatteryUnrestricted = { openBatteryUnrestrictedSettings(context) },
        )
    }
  }

  renameTarget?.let { target ->
    RenameRecordingDialog(
      currentName = target.displayName,
      onDismiss = { renameTarget = null },
      onConfirm = { newName ->
        viewModel.renameRecording(target, newName)
        renameTarget = null
      },
    )
  }

  deleteTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      title = { Text("Delete recording?") },
      text = { Text("Delete \"${target.displayName}\"? This cannot be undone.") },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.deleteRecording(target)
            deleteTarget = null
          },
        ) {
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun HomeTab(
  padding: PaddingValues,
  runtimeState: RecorderRuntimeState,
  setupStatus: SetupStatus,
  autoRecordEnabled: Boolean,
  allAppsAndPhoneEnabled: Boolean,
  samsungModeEnabled: Boolean,
  elapsedSeconds: Long,
  limitBannerDismissed: Boolean,
  setupExpanded: Boolean,
  onToggleSetupExpand: () -> Unit,
  onDismissLimitBanner: () -> Unit,
  onToggleManualRecord: () -> Unit,
  onRequestMic: () -> Unit,
  onRequestPhone: () -> Unit,
  onRequestNotifications: () -> Unit,
  onOpenNotificationListener: () -> Unit,
  onOpenAccessibility: () -> Unit,
  onRequestBatteryUnrestricted: () -> Unit,
  onOpenAppInfo: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize().padding(padding),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      StatusHeroCard(
        runtimeState = runtimeState,
        setupStatus = setupStatus,
        autoRecordEnabled = autoRecordEnabled,
        allAppsAndPhoneEnabled = allAppsAndPhoneEnabled,
        samsungModeEnabled = samsungModeEnabled,
        elapsedSeconds = elapsedSeconds,
        onToggleManualRecord = onToggleManualRecord,
      )
    }

    if (!limitBannerDismissed) {
      item {
        HonestyNoticeCard(onDismiss = onDismissLimitBanner)
      }
    }

    item {
      SetupChecklistCard(
        setupStatus = setupStatus,
        samsungModeEnabled = samsungModeEnabled,
        expanded = setupExpanded,
        onToggleExpand = onToggleSetupExpand,
        onRequestMic = onRequestMic,
        onRequestPhone = onRequestPhone,
        onRequestNotifications = onRequestNotifications,
        onOpenNotificationListener = onOpenNotificationListener,
        onOpenAccessibility = onOpenAccessibility,
        onRequestBatteryUnrestricted = onRequestBatteryUnrestricted,
        onOpenAppInfo = onOpenAppInfo,
      )
    }

    if (runtimeState.recentEvents.isNotEmpty()) {
      item {
        Card(modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              "Live Activity Log",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            runtimeState.recentEvents.forEach { event ->
              Text(
                text = event,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    item {
      WatermarkFooter()
    }
  }
}

@Composable
private fun RecordingsTab(
  padding: PaddingValues,
  recordings: List<RecordingItem>,
  playbackState: PlaybackState,
  saveFolderLabel: String,
  onRefresh: () -> Unit,
  onTogglePlay: (RecordingItem) -> Unit,
  onSeek: (Int) -> Unit,
  onShare: (RecordingItem) -> Unit,
  onRename: (RecordingItem) -> Unit,
  onDelete: (RecordingItem) -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize().padding(padding),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            "Saved Recordings (${recordings.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            "Folder: $saveFolderLabel",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        TextButton(onClick = onRefresh) { Text("Refresh") }
      }
    }

    if (recordings.isEmpty()) {
      item {
        Card(
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Mic,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("No recordings yet", style = MaterialTheme.typography.titleSmall)
            Text(
              "Completed calls and test recordings are saved to $saveFolderLabel.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }
      }
    } else {
      items(recordings, key = { it.uriString }) { item ->
        RecordingCard(
          item = item,
          playbackState = playbackState,
          onTogglePlay = { onTogglePlay(item) },
          onSeek = onSeek,
          onShare = { onShare(item) },
          onRename = { onRename(item) },
          onDelete = { onDelete(item) },
        )
      }
    }

    item { WatermarkFooter() }
  }
}

@Composable
private fun SettingsTab(
  padding: PaddingValues,
  autoRecordEnabled: Boolean,
  allAppsAndPhoneEnabled: Boolean,
  samsungModeEnabled: Boolean,
  selectedSource: AudioSourceOption,
  saveFolderLabel: String,
  hasCustomFolder: Boolean,
  onAutoRecordChanged: (Boolean) -> Unit,
  onAllAppsChanged: (Boolean) -> Unit,
  onSamsungModeChanged: (Boolean) -> Unit,
  onPickFolder: () -> Unit,
  onResetFolder: () -> Unit,
  onSourceSelected: (AudioSourceOption) -> Unit,
  onOpenAppInfo: () -> Unit,
  onRequestBatteryUnrestricted: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize().padding(padding),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            "Call Detection",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Auto-Record Calls", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
              Text(
                "Starts automatically when a call connects",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(checked = autoRecordEnabled, onCheckedChange = onAutoRecordChanged)
          }

          HorizontalDivider()

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                "All Phones & All Apps Mode",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
              Text(
                if (allAppsAndPhoneEnabled) {
                  "Cellular Phone + WhatsApp, Discord, Telegram, Zoom, Meet"
                } else {
                  "WhatsApp & WA Business only"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(checked = allAppsAndPhoneEnabled, onCheckedChange = onAllAppsChanged)
          }
        }
      }
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
          CardDefaults.cardColors(
            containerColor =
              if (samsungModeEnabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
              else MaterialTheme.colorScheme.surface,
          ),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(20.dp))
              Column {
                Text(
                  "Samsung One UI Mode",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  "Optimized for Galaxy S23/One UI: dual-mic Camcorder profile & One UI triggers.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Switch(checked = samsungModeEnabled, onCheckedChange = onSamsungModeChanged)
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenAppInfo) {
              Text("Allow Restricted Settings")
            }
            OutlinedButton(onClick = onRequestBatteryUnrestricted) {
              Text("Unrestricted Battery")
            }
          }
        }
      }
    }

    item {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Save Recordings Folder",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = saveFolderLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPickFolder) {
              Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Choose Folder")
            }
            if (hasCustomFolder) {
              TextButton(onClick = onResetFolder) { Text("Use Downloads/Call Record") }
            }
          }
        }
      }
    }

    item {
      Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            "Microphone Source Profile",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          AudioSourceOption.entries.forEach { option ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = selectedSource == option,
                onClick = { onSourceSelected(option) },
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(option.label, style = MaterialTheme.typography.bodyMedium)
                Text(
                  option.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    }

    item { WatermarkFooter() }
  }
}

@Composable
private fun StatusHeroCard(
  runtimeState: RecorderRuntimeState,
  setupStatus: SetupStatus,
  autoRecordEnabled: Boolean,
  allAppsAndPhoneEnabled: Boolean,
  samsungModeEnabled: Boolean,
  elapsedSeconds: Long,
  onToggleManualRecord: () -> Unit,
) {
  val containerColor =
    when {
      runtimeState.isRecording -> MaterialTheme.colorScheme.errorContainer
      setupStatus.isMinimumReady && autoRecordEnabled -> MaterialTheme.colorScheme.primaryContainer
      else -> MaterialTheme.colorScheme.surfaceVariant
    }

  Card(
    colors = CardDefaults.cardColors(containerColor = containerColor),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column {
        val scopeName =
          if (allAppsAndPhoneEnabled) "All Phone & VoIP Calls" else "WhatsApp Calls Only"
        val modeSuffix = if (samsungModeEnabled) " • Samsung Mode" else ""
        val headline =
          when {
            runtimeState.isRecording -> "Recording: ${runtimeState.callerLabel}"
            !setupStatus.isMinimumReady -> "Setup Required (${setupStatus.completedCount}/6)"
            autoRecordEnabled -> "Armed: $scopeName"
            else -> "Auto-Record Paused"
          }
        Text(
          text = headline,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        val subline =
          when {
            runtimeState.isRecording ->
              "${formatElapsed(elapsedSeconds)} • ${runtimeState.activeSourceLabel}"
            !setupStatus.isMinimumReady ->
              "Complete the checklist below (enable Accessibility for hands-free Android 14+ start)."
            autoRecordEnabled ->
              "Ready in background$modeSuffix. Quick Panel tile \"Call Record\" also available."
            else -> "Use Start Test Recording or re-enable Auto-Record in Settings."
          }
        Text(text = subline, style = MaterialTheme.typography.bodySmall)
      }

      if (runtimeState.isRecording) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.VolumeUp,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                if (runtimeState.isSpeakerphoneActive) {
                  "Speakerphone ON — capturing room + mic"
                } else {
                  "Speakerphone OFF — turn on Speakerphone for two-way audio"
                },
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      runtimeState.lastError?.let { error ->
        Text(
          text = error,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      if (runtimeState.isRecording) {
        Button(
          onClick = onToggleManualRecord,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
          Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Stop Recording")
        }
      } else {
        FilledTonalButton(onClick = onToggleManualRecord) {
          Icon(
            Icons.Default.FiberManualRecord,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text("Start Test Recording")
        }
      }
    }
  }
}

@Composable
private fun HonestyNoticeCard(onDismiss: () -> Unit) {
  Card(
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
      ),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(
          "One UI / Android 11+ Quick Tip",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
      }
      Text(
        "1) On Samsung One UI, open App Info → ⋮ → Allow restricted settings before turning on Call Detector / Accessibility.\n" +
          "2) Enable Accessibility Helper for automatic hands-free start on Android 14+.\n" +
          "3) Unrooted Android blocks tapping internal VoIP streams — switch calls to Speakerphone for two-way audio.",
        style = MaterialTheme.typography.bodySmall,
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDismiss) { Text("Got it") }
      }
    }
  }
}

@Composable
private fun SetupChecklistCard(
  setupStatus: SetupStatus,
  samsungModeEnabled: Boolean,
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  onRequestMic: () -> Unit,
  onRequestPhone: () -> Unit,
  onRequestNotifications: () -> Unit,
  onOpenNotificationListener: () -> Unit,
  onOpenAccessibility: () -> Unit,
  onRequestBatteryUnrestricted: () -> Unit,
  onOpenAppInfo: () -> Unit,
) {
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            "Permissions & Setup (${setupStatus.completedCount}/6)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            if (setupStatus.isMinimumReady) "Core permissions granted" else "Tap items below to complete setup",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onToggleExpand) {
          Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = "Toggle setup checklist",
          )
        }
      }

      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier.padding(top = 8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (samsungModeEnabled && (!setupStatus.hasNotificationListener || !setupStatus.hasAccessibilityHelper)) {
            OutlinedButton(
              onClick = onOpenAppInfo,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Step 0 (Samsung): App Info → ⋮ → Allow restricted settings")
            }
          }
          SetupRow(
            title = "1. Microphone Permission",
            subtitle = "Required to capture call audio.",
            done = setupStatus.hasMicPermission,
            actionLabel = "Allow",
            onAction = onRequestMic,
          )
          SetupRow(
            title = "2. Phone State Permission",
            subtitle = "Detects cellular calls when All-Phone toggle is ON.",
            done = setupStatus.hasPhonePermission,
            actionLabel = "Allow",
            onAction = onRequestPhone,
          )
          SetupRow(
            title = "3. Notifications Permission",
            subtitle = "Shows recording status & fallback tap trigger.",
            done = setupStatus.hasNotificationPermission,
            actionLabel = "Allow",
            onAction = onRequestNotifications,
          )
          SetupRow(
            title = "4. Notification Access (Call Detector)",
            subtitle = "Detects WhatsApp, Discord, Telegram, Zoom, Meet calls.",
            done = setupStatus.hasNotificationListener,
            actionLabel = "Enable",
            onAction = onOpenNotificationListener,
          )
          SetupRow(
            title = "5. Accessibility Helper (Hands-free Android 14+)",
            subtitle = "Allows automatic start when a call screen opens.",
            done = setupStatus.hasAccessibilityHelper,
            actionLabel = "Open",
            onAction = onOpenAccessibility,
          )
          SetupRow(
            title = "6. Unrestricted Battery",
            subtitle = "Prevents One UI Sleeping Apps from killing detection.",
            done = setupStatus.isIgnoringBatteryOptimizations,
            actionLabel = "Allow",
            onAction = onRequestBatteryUnrestricted,
          )
        }
      }
    }
  }
}

@Composable
private fun SetupRow(
  title: String,
  subtitle: String,
  done: Boolean,
  actionLabel: String,
  onAction: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
      contentDescription = null,
      tint =
        if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(20.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (!done) {
      OutlinedButton(
        onClick = onAction,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
      ) {
        Text(actionLabel)
      }
    }
  }
}

@Composable
private fun RecordingCard(
  item: RecordingItem,
  playbackState: PlaybackState,
  onTogglePlay: () -> Unit,
  onSeek: (Int) -> Unit,
  onShare: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
) {
  val isCurrent = playbackState.playingUriString == item.uriString
  val isPlaying = isCurrent && playbackState.isPlaying

  Card(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onTogglePlay) {
          Icon(
            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = item.displayName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              "${formatDateTime(item.createdAtMs)} • ${formatDurationMs(item.durationMs)} • ${formatSize(item.sizeBytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onShare) {
          Icon(Icons.Default.Share, contentDescription = "Share")
        }
        IconButton(onClick = onRename) {
          Icon(Icons.Default.Edit, contentDescription = "Rename")
        }
        IconButton(onClick = onDelete) {
          Icon(
            Icons.Default.Delete,
            contentDescription = "Delete",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }

      if (isCurrent && playbackState.durationMs > 0) {
        Column {
          Slider(
            value = playbackState.positionMs.toFloat().coerceIn(0f, playbackState.durationMs.toFloat()),
            onValueChange = { onSeek(it.toInt()) },
            valueRange = 0f..playbackState.durationMs.toFloat(),
            modifier = Modifier.fillMaxWidth().height(28.dp),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              formatDurationMs(playbackState.positionMs.toLong()),
              style = MaterialTheme.typography.labelSmall,
            )
            Text(
              formatDurationMs(playbackState.durationMs.toLong()),
              style = MaterialTheme.typography.labelSmall,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun RenameRecordingDialog(
  currentName: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var text by remember(currentName) { mutableStateOf(currentName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Rename recording") },
    text = {
      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        singleLine = true,
        label = { Text("Name") },
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(text) },
        enabled = text.isNotBlank(),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun WatermarkFooter() {
  Text(
    text = "Call Record • made by darshil",
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
  )
}

@SuppressLint("BatteryLife")
private fun openBatteryUnrestrictedSettings(context: Context) {
  val directIntent =
    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
      data = Uri.parse("package:${context.packageName}")
    }
  runCatching { context.startActivity(directIntent) }
    .onFailure {
      runCatching {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
      }
    }
}

private fun openAppInfoSettings(context: Context) {
  val intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
      data = Uri.parse("package:${context.packageName}")
    }
  runCatching { context.startActivity(intent) }
}

private fun formatElapsed(seconds: Long): String {
  val mins = seconds / 60
  val secs = seconds % 60
  return String.format(Locale.US, "%02d:%02d", mins, secs)
}

private fun formatDurationMs(ms: Long): String = formatElapsed((ms / 1000L).coerceAtLeast(0L))

private fun formatDateTime(epochMs: Long): String =
  SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(epochMs))

private fun formatSize(bytes: Long): String {
  val kb = bytes / 1024.0
  return if (kb < 1024.0) {
    String.format(Locale.US, "%.0f KB", kb)
  } else {
    String.format(Locale.US, "%.1f MB", kb / 1024.0)
  }
}
