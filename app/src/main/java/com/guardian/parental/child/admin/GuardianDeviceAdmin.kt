package com.guardian.parental.child.admin

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Uninstall protection (v1.4.0): a plain device-admin receiver with the
 * minimum policy set (see res/xml/device_admin.xml — no wipe, no lock,
 * no password rules). While active, Android blocks uninstalling
 * Guardian until admin is deactivated in system settings, which makes
 * accidental/casual removal harder. It is fully visible: Android lists
 * "Safenest protection" in Settings > Security > Device admin apps,
 * and the child setup checklist + Settings explain it and gate the
 * in-app route to deactivation behind the parent PIN. Honest limit:
 * anyone holding the phone can still deactivate it in Android Settings
 * — Android does not let an app PIN-lock that system screen.
 */
class GuardianDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
    }
}

object GuardianDeviceAdmin {
    fun component(context: Context): ComponentName =
        ComponentName(context, GuardianDeviceAdminReceiver::class.java)

    fun isActive(context: Context): Boolean = try {
        val manager = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
            as? DevicePolicyManager
        manager?.isAdminActive(component(context)) == true
    } catch (e: Exception) {
        false
    }

    /** System consent screen: "Activate Safenest protection?" */
    fun requestIntent(context: Context): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(context))
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Safenest protection makes Safenest harder to uninstall " +
                    "by accident. It does not wipe, lock or hide anything. " +
                    "You can turn it off later in Android Settings > " +
                    "Security > Device admin apps."
            )
        }

    /** Android's device-admin list (where deactivation happens). */
    fun settingsIntent(): Intent =
        Intent(Settings.ACTION_SECURITY_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
