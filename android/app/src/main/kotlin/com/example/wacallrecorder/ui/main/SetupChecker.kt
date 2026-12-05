package com.example.wacallrecorder.ui.main

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.wacallrecorder.model.SetupStatus
import com.example.wacallrecorder.service.WhatsAppAccessibilityService

object SetupChecker {
  fun inspect(context: Context): SetupStatus {
    val hasMic =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    val hasPhone =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED

    val hasNotifications =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }

    val hasListener =
      NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    val enabledA11y =
      am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty()
    val hasA11y =
      enabledA11y.any { info ->
        info.resolveInfo?.serviceInfo?.packageName == context.packageName &&
          info.resolveInfo?.serviceInfo?.name == WhatsAppAccessibilityService::class.java.name
      }

    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val ignoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

    return SetupStatus(
      hasMicPermission = hasMic,
      hasPhonePermission = hasPhone,
      hasNotificationPermission = hasNotifications,
      hasNotificationListener = hasListener,
      hasAccessibilityHelper = hasA11y,
      isIgnoringBatteryOptimizations = ignoringBattery,
    )
  }
}
