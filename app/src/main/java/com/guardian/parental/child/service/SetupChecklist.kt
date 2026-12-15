package com.guardian.parental.child.service

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.guardian.core.data.GuardianPreferences
import com.guardian.core.device.ChecklistKeys
import com.guardian.core.device.DeviceActions
import com.guardian.core.device.UsageStatsProvider
import com.guardian.parental.child.admin.GuardianDeviceAdmin
import kotlinx.coroutines.flow.first

/**
 * Live evaluation of the child setup checklist (v1.4.0). Every tick is
 * a real Android state check — never assumed. Used by the checklist
 * screen, Child Settings and the status publisher that syncs ticks to
 * the parent (device_status/{deviceId}.checklist).
 */
object SetupChecklist {

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED

    fun notificationsGranted(context: Context): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager
        if (manager != null && !manager.areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            granted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun batteryOptimizationExempt(context: Context): Boolean = try {
        val manager = context.getSystemService(Context.POWER_SERVICE)
            as? PowerManager
        manager?.isIgnoringBatteryOptimizations(context.packageName) == true
    } catch (e: Exception) {
        false
    }

    suspend fun evaluate(context: Context): Map<String, Boolean> {
        val preferences = GuardianPreferences(context)
        val backgroundOn = preferences.backgroundConnection.first()
        // Realme/Oppo: "No restrictions" + Background autostart ON is the
        // real exemption, but PowerManager still reports false because
        // the OEM hides the Android whitelist. A manual "I did this"
        // confirmation then counts as done, synced with an honest
        // "confirmed by you" flag (never presented as system-verified).
        val batteryExempt = batteryOptimizationExempt(context)
        val batteryConfirmed = !batteryExempt &&
            preferences.batteryOptConfirmed.first()
        return linkedMapOf(
            ChecklistKeys.NOTIFICATIONS to notificationsGranted(context),
            ChecklistKeys.LOCATION to (
                granted(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
                    granted(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                ),
            ChecklistKeys.USAGE_ACCESS to UsageStatsProvider(context).hasUsageAccess(),
            ChecklistKeys.CAMERA to granted(context, Manifest.permission.CAMERA),
            ChecklistKeys.MICROPHONE to
                granted(context, Manifest.permission.RECORD_AUDIO),
            ChecklistKeys.MEDIA to DeviceActions.hasMediaPermission(context),
            ChecklistKeys.BATTERY_OPTIMIZATION to (batteryExempt || batteryConfirmed),
            ChecklistKeys.BATTERY_OPTIMIZATION_CONFIRMED to batteryConfirmed,
            // On means the toggle is on AND the service is actually up.
            ChecklistKeys.BACKGROUND_CONNECTION to
                (backgroundOn && GuardianService.isRunning),
            ChecklistKeys.FILTER_VPN to FilterVpnService.isRunning,
            ChecklistKeys.DEVICE_ADMIN to GuardianDeviceAdmin.isActive(context)
        )
    }
}
