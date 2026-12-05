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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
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
  val selectedSource by viewModel.selectedAudioSource.collectAsStateWithLifecycle()
  val customFolderLabel by viewModel.customFolderLabel.collectAsStateWithLifecycle()
  val limitBannerDismissed by viewModel.limitBannerDismissed.collectAsStateWithLifecycle()
  val setupStatus by viewModel.setupStatus.collectAsStateWithLifecycle()
  val recordings by viewModel.recordings.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  val elapsedSeconds by viewModel.elapsedSeconds.collectAsStateWithLifecycle()

  var setupExpanded by remember(setupStatus.isMinimumReady) {
    mutableStateOf(!setupStatus.isMinimumReady)
  }
  var settingsExpanded by remember { mutableStateOf(true) }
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
              "Android 11+ • made by darshil",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
          ),
      )
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        StatusHeroCard(
          runtimeState = runtimeState,
          setupStatus = setupStatus,
          autoRecordEnabled = autoRecordEnabled,
          allAppsAndPhoneEnabled = allAppsAndPhoneEnabled,
          elapsedSeconds = elapsedSeconds,
          onToggleManualRecord = {
            if (!setupStatus.hasMicPermission) {
              micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
              viewModel.toggleManualRecording()
            }
          },
        )
      }

      if (!limitBannerDismissed) {
        item {
          HonestyNoticeCard(onDismiss = { viewModel.dismissLimitBanner() })
        }
      }

      item {
        SetupChecklistCard(
          setupStatus = setupStatus,
          expanded = setupExpanded,
          onToggleExpand = { setupExpanded = !setupExpanded },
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
        )
      }

      item {
        SettingsCard(
          autoRecordEnabled = autoRecordEnabled,
          allAppsAndPhoneEnabled = allAppsAndPhoneEnabled,
          selectedSource = selectedSource,
          saveFolderLabel = customFolderLabel ?: "Downloads/Call Record (Default)",
          hasCustomFolder = customFolderLabel != null,
          expanded = settingsExpanded,
          onToggleExpand = { settingsExpanded = !settingsExpanded },
          onAutoRecordChanged = { viewModel.setAutoRecordEnabled(it) },
          onAllAppsChanged = { viewModel.setAllAppsAndPhoneEnabled(it) },
          onPickFolder = { folderPickerLauncher.launch(null) },
          onResetFolder = { viewModel.resetSaveFolderToDefault() },
          onSourceSelected = { viewModel.setAudioSource(it) },
        )
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Saved Recordings (${recordings.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          TextButton(onClick = { viewModel.refreshRecordings() }) {
            Text("Refresh")
          }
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
              modifier = Modifier.fillMaxWidth().padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                "No recordings yet",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
              )
              Text(
                "Saved recordings appear in ${customFolderLabel ?: "Downloads/Call Record"}. Tap Start Test Recording to test now.",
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
            onTogglePlay = { viewModel.togglePlayback(item) },
            onSeek = { viewModel.seekPlayback(it) },
            onShare = {
              val shareIntent = viewModel.createShareIntent(item)
              context.startActivity(Intent.createChooser(shareIntent, "Share recording"))
            },
            onRename = { renameTarget = item },
            onDelete = { deleteTarget = item },
          )
        }
      }

      item {
        Text(
          text = "Call Record • made by darshil",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
      }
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
        TextButton(onClick = { deleteTarget = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun StatusHeroCard(
  runtimeState: RecorderRuntimeState,
  setupStatus: SetupStatus,
  autoRecordEnabled: Boolean,
  allAppsAndPhoneEnabled: Boolean,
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
              "Grant Mic, Notifications, and Call Detector access below."
            autoRecordEnabled ->
              "Autostarts after reboot. Quick Panel tile \"Call Record\" is also available."
            else -> "Use Start Test Recording or re-enable Auto-Record below."
          }
        Text(
          text = subline,
          style = MaterialTheme.typography.bodySmall,
        )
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
                  "Speakerphone OFF — enable Speakerphone for two-way audio"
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

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
          "Android 11+ Recording Note",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
      }
      Text(
        "Unrooted Android blocks third-party apps from tapping internal VoIP downlink streams directly. " +
          "Your mic records on any phone (Android 11+), and switching to Speakerphone captures both sides. " +
          "On Android 14+, if background mic start is restricted, tap the heads-up notification or Quick Panel tile.",
        style = MaterialTheme.typography.bodySmall,
      )
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDismiss) {
          Text("Got it")
        }
      }
    }
  }
}

@Composable
private fun SetupChecklistCard(
  setupStatus: SetupStatus,
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  onRequestMic: () -> Unit,
  onRequestPhone: () -> Unit,
  onRequestNotifications: () -> Unit,
  onOpenNotificationListener: () -> Unit,
  onOpenAccessibility: () -> Unit,
  onRequestBatteryUnrestricted: () -> Unit,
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
            "System Permissions & Setup (${setupStatus.completedCount}/6)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            if (setupStatus.isMinimumReady) "Core setup complete" else "Required for auto-detection",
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
            subtitle = "Shows recording indicator & Android 14+ tap trigger.",
            done = setupStatus.hasNotificationPermission,
            actionLabel = "Allow",
            onAction = onRequestNotifications,
          )
          SetupRow(
            title = "4. Notification Access (Call Detector)",
            subtitle = "Detects WhatsApp, Telegram, Discord, Zoom, Meet calls.",
            done = setupStatus.hasNotificationListener,
            actionLabel = "Enable",
            onAction = onOpenNotificationListener,
          )
          SetupRow(
            title = "5. Accessibility Helper (Recommended)",
            subtitle = "Improves call detection reliability on One UI & OEM skins.",
            done = setupStatus.hasAccessibilityHelper,
            actionLabel = "Open",
            onAction = onOpenAccessibility,
          )
          SetupRow(
            title = "6. Unrestricted Battery",
            subtitle = "Prevents OS task killers from stopping background detection.",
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
private fun SettingsCard(
  autoRecordEnabled: Boolean,
  allAppsAndPhoneEnabled: Boolean,
  selectedSource: AudioSourceOption,
  saveFolderLabel: String,
  hasCustomFolder: Boolean,
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  onAutoRecordChanged: (Boolean) -> Unit,
  onAllAppsChanged: (Boolean) -> Unit,
  onPickFolder: () -> Unit,
  onResetFolder: () -> Unit,
  onSourceSelected: (AudioSourceOption) -> Unit,
) {
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            "Auto-Record Calls",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            "Starts automatically when a call connects",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(checked = autoRecordEnabled, onCheckedChange = onAutoRecordChanged)
        IconButton(onClick = onToggleExpand) {
          Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = "Recording settings",
          )
        }
      }

      AnimatedVisibility(visible = expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

          HorizontalDivider()

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              "Save Recordings Folder",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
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
                Icon(
                  Icons.Default.FolderOpen,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Choose Folder")
              }
              if (hasCustomFolder) {
                TextButton(onClick = onResetFolder) {
                  Text("Use Downloads/Call Record")
                }
              }
            }
          }

          HorizontalDivider()

          Text(
            "Microphone Source Profile",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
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
