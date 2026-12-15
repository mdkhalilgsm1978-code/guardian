package com.guardian.parental.child.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianTopBar
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.device.ChecklistKeys
import com.guardian.parental.child.admin.GuardianDeviceAdmin
import com.guardian.parental.child.viewmodel.ChildViewModel

/**
 * Child setup checklist (v1.4.0): every item is a real Android state
 * check with a Fix button that opens the right permission request or
 * system settings screen. Ticks sync to the parent (Devices screen).
 * Nothing here is hidden — each item says what it is for.
 */
@Composable
fun SetupChecklistScreen(viewModel: ChildViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val checklist by viewModel.checklist.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<String?>(null) }
    var showAdminConsent by remember { mutableStateOf(false) }
    var showAdminOffGate by remember { mutableStateOf(false) }

    fun refresh() = viewModel.refreshChecklist()

    // Re-check on open and whenever we return from system settings.
    LaunchedEffect(Unit) { refresh() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val singlePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refresh() }
    val multiplePermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refresh() }
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refresh() }
    val vpnConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onFilterVpnConsentGranted()
        } else {
            message = "VPN permission was not granted, so the website " +
                "filter is not running."
        }
        refresh()
    }

    fun openSettings(intent: Intent, fallback: Intent? = null) {
        try {
            settingsLauncher.launch(intent)
        } catch (e: Exception) {
            try {
                if (fallback != null) settingsLauncher.launch(fallback)
                else message = "Could not open that settings screen on this phone."
            } catch (e2: Exception) {
                message = "Could not open that settings screen on this phone."
            }
        }
    }

    fun fix(key: String) {
        when (key) {
            ChecklistKeys.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    singlePermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openSettings(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                }
            }
            ChecklistKeys.LOCATION -> multiplePermissions.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            ChecklistKeys.USAGE_ACCESS -> openSettings(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            ChecklistKeys.CAMERA ->
                singlePermission.launch(Manifest.permission.CAMERA)
            ChecklistKeys.MICROPHONE ->
                singlePermission.launch(Manifest.permission.RECORD_AUDIO)
            ChecklistKeys.MEDIA -> multiplePermissions.launch(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    arrayOf(
                        Manifest.permission.READ_MEDIA_IMAGES,
                        Manifest.permission.READ_MEDIA_VIDEO
                    )
                } else {
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                }
            )
            ChecklistKeys.BATTERY_OPTIMIZATION -> openSettings(
                // List first: on Realme/Oppo the per-app request intent
                // opens "Battery details", where "No restrictions" does
                // NOT set the Android whitelist, so the tick never came.
                // The list lets the user pick Guardian > Don't optimize
                // where the OEM exposes it; the request intent is the
                // fallback, and "I did this" covers OEMs hiding both.
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + context.packageName)
                )
            )
            ChecklistKeys.BACKGROUND_CONNECTION ->
                viewModel.enableBackgroundConnectionFromChecklist()
            ChecklistKeys.FILTER_VPN -> {
                val consent = VpnService.prepare(context)
                if (consent == null) {
                    viewModel.onFilterVpnConsentGranted()
                    refresh()
                } else {
                    vpnConsentLauncher.launch(consent)
                }
            }
            ChecklistKeys.DEVICE_ADMIN -> {
                if (GuardianDeviceAdmin.isActive(context)) {
                    showAdminOffGate = true
                } else {
                    showAdminConsent = true
                }
            }
        }
    }

    val done = ChecklistKeys.ITEMS.count { checklist[it.first] == true }

    Column(Modifier.fillMaxSize()) {
        GuardianTopBar(title = "Setup checklist", onBack = onBack)
        Column(
            Modifier.fillMaxSize().padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard {
                Text(
                    "$done of ${ChecklistKeys.ITEMS.size} done",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "These make Guardian work properly on this phone. " +
                        "Your parent can see these ticks in Guardian " +
                        "Parent > Devices. Nothing is hidden: every item " +
                        "is a normal Android permission or setting you " +
                        "can change.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Re-check now",
                    onClick = { refresh() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (message != null) {
                SectionCard {
                    Text(message!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            ChecklistKeys.ITEMS.forEach { (key, title, description) ->
                val ok = checklist[key] == true
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (ok) Icons.Filled.CheckCircle
                            else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = if (ok) "Done" else "Not done",
                            tint = if (ok) GuardianColors.Success
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.SemiBold)
                            Text(
                                description,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (key == ChecklistKeys.BATTERY_OPTIMIZATION && ok &&
                                checklist[ChecklistKeys.BATTERY_OPTIMIZATION_CONFIRMED] == true
                            ) {
                                Text(
                                    "Done — confirmed by you (this phone " +
                                        "hides the Android setting, so " +
                                        "Guardian cannot verify it directly).",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (key == ChecklistKeys.BATTERY_OPTIMIZATION && !ok) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Already chose No restrictions and " +
                                        "turned Background autostart ON, " +
                                        "but no tick? Some phones " +
                                        "(Realme/Oppo) hide this setting " +
                                        "from apps.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(6.dp))
                                SecondaryButton(
                                    text = "I did this",
                                    onClick = {
                                        viewModel.confirmBatteryOptimization()
                                    }
                                )
                            }
                            if (key == ChecklistKeys.DEVICE_ADMIN && ok) {
                                Text(
                                    "On — Guardian cannot be uninstalled " +
                                        "until this is turned off in " +
                                        "Android Settings (parent PIN " +
                                        "needed here first).",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        if (!ok) {
                            Spacer(Modifier.width(8.dp))
                            SecondaryButton(text = "Fix", onClick = { fix(key) })
                        } else if (key == ChecklistKeys.DEVICE_ADMIN) {
                            Spacer(Modifier.width(8.dp))
                            SecondaryButton(
                                text = "Turn off",
                                onClick = { fix(key) }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showAdminConsent) {
        AlertDialog(
            onDismissRequest = { showAdminConsent = false },
            title = { Text("Uninstall protection") },
            text = {
                Text(
                    "Android will ask you to activate \"Guardian " +
                        "protection\" as a device admin. While it is on, " +
                        "Guardian cannot be uninstalled by accident — " +
                        "admin must be turned off first in Android " +
                        "Settings > Security > Device admin apps.\n\n" +
                        "It does not wipe, lock or hide anything, and " +
                        "Guardian never uses it to control this phone. " +
                        "Turning it off from Guardian needs the parent PIN."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showAdminConsent = false
                    openSettings(GuardianDeviceAdmin.requestIntent(context))
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showAdminConsent = false }) {
                    Text("Not now")
                }
            }
        )
    }
    if (showAdminOffGate) {
        AdminOffGateDialog(
            viewModel = viewModel,
            onDismiss = { showAdminOffGate = false },
            onAccepted = {
                showAdminOffGate = false
                openSettings(GuardianDeviceAdmin.settingsIntent())
            }
        )
    }
}

/**
 * Parent-PIN gate before opening Android's device-admin settings.
 * Honest limit, stated in the dialog: Android's own deactivation
 * screen cannot be PIN-locked by any app.
 */
@Composable
fun AdminOffGateDialog(
    viewModel: ChildViewModel,
    onDismiss: () -> Unit,
    onAccepted: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Parent PIN needed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Turning off uninstall protection needs the parent " +
                        "PIN (disconnect code). After that, Android " +
                        "Settings opens where \"Guardian protection\" " +
                        "can be deactivated.\n\nHonest limit: Android " +
                        "does not let any app PIN-lock its own device-" +
                        "admin screen, so someone holding this phone " +
                        "could still deactivate it directly in Android " +
                        "Settings. This makes removal harder, not " +
                        "impossible."
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text("Parent PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                viewModel.verifyParentCodeForAdmin(pin) { ok, text ->
                    if (ok) onAccepted() else error = text
                }
            }) { Text("Continue") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** Uninstall-protection card for Child Settings (same flow as checklist). */
@Composable
fun UninstallProtectionCard(viewModel: ChildViewModel) {
    val context = LocalContext.current
    var active by remember { mutableStateOf(GuardianDeviceAdmin.isActive(context)) }
    var showConsent by remember { mutableStateOf(false) }
    var showOffGate by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        active = GuardianDeviceAdmin.isActive(context)
        viewModel.refreshChecklist()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                active = GuardianDeviceAdmin.isActive(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    SectionCard {
        Text("Uninstall protection", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (active) {
                "On — \"Guardian protection\" device admin is active, so " +
                    "Guardian cannot be uninstalled until it is turned " +
                    "off in Android Settings. It does not wipe, lock " +
                    "or hide anything."
            } else {
                "Off — turn on \"Guardian protection\" (Android device " +
                    "admin) so Guardian cannot be uninstalled by " +
                    "accident. Android asks for your consent first; " +
                    "it does not wipe, lock or hide anything."
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        if (message != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                message!!,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.height(10.dp))
        if (active) {
            SecondaryButton(
                text = "Turn off (parent PIN needed)",
                onClick = { showOffGate = true },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            PremiumButton(
                text = "Turn on uninstall protection",
                onClick = { showConsent = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("Uninstall protection") },
            text = {
                Text(
                    "Android will ask you to activate \"Guardian " +
                        "protection\" as a device admin. While it is on, " +
                        "Guardian cannot be uninstalled by accident — " +
                        "admin must be turned off first in Android " +
                        "Settings > Security > Device admin apps.\n\n" +
                        "It does not wipe, lock or hide anything. " +
                        "Turning it off from Guardian needs the parent PIN."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConsent = false
                    try {
                        settingsLauncher.launch(
                            GuardianDeviceAdmin.requestIntent(context)
                        )
                    } catch (e: Exception) {
                        message = "Could not open the device-admin screen " +
                            "on this phone."
                    }
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showConsent = false }) {
                    Text("Not now")
                }
            }
        )
    }
    if (showOffGate) {
        AdminOffGateDialog(
            viewModel = viewModel,
            onDismiss = { showOffGate = false },
            onAccepted = {
                showOffGate = false
                try {
                    settingsLauncher.launch(GuardianDeviceAdmin.settingsIntent())
                } catch (e: Exception) {
                    message = "Could not open Android Settings on this phone."
                }
            }
        )
    }
}
