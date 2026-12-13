package com.guardian.parental.ui

import android.Manifest
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.guardian.core.designsystem.ActivityChart
import com.guardian.core.designsystem.BatteryCard
import com.guardian.core.designsystem.ErrorState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.LocationCard
import com.guardian.core.designsystem.PermissionStatusCard
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.SettingToggleRow
import com.guardian.core.designsystem.UsageStatisticsCard
import com.guardian.core.logic.Format
import com.guardian.parental.viewmodel.ParentViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PairDeviceScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val pairingCode by viewModel.pairingCode.collectAsStateWithLifecycle()
    val disconnectCode by viewModel.disconnectCode.collectAsStateWithLifecycle()
    val disconnectExpiry by viewModel.disconnectCodeExpiry.collectAsStateWithLifecycle()
    val remoteConfig by viewModel.remoteConfig.collectAsStateWithLifecycle()
    val remoteToggles by viewModel.remoteToggles.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pairingCode) {
        qrBitmap = pairingCode?.let {
            try {
                viewModel.pairingManager.qrBitmap(it.qrPayload())
            } catch (e: Exception) {
                null
            }
        }
    }

    // Parent-controlled child settings: synced value wins, then the
    // child-reported state, then the previous default.
    fun configValue(key: String, default: Boolean): Boolean =
        remoteConfig[key] ?: remoteToggles[key] ?: default

    ScreenScaffold(title = "Pair device", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "On the child phone, choose Child mode and enter your email and " +
                    "the code below. No parent password is needed on the child " +
                    "phone, and nothing has to be typed back here — the device " +
                    "connects automatically. Codes expire after 10 minutes and " +
                    "work once. Everything Guardian does stays visible on the child phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (statusMessage != null) {
                SectionCard { Text(statusMessage!!) }
            }
            SectionCard {
                Text("1. Generate a code for the child device", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                PremiumButton(
                    text = if (pairingCode == null) "Generate pairing code" else "Generate new code",
                    onClick = { viewModel.generatePairingCode() },
                    modifier = Modifier.fillMaxWidth()
                )
                pairingCode?.let { code ->
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Parent email (enter this on the child phone):",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        viewModel.pairingEmail.ifBlank { "(sign in with your parent account first)" },
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        code.code.chunked(3).joinToString(" "),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = GuardianColors.Accent
                    )
                    Text(
                        "Expires ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(code.expiresAtMillis))}. " +
                            "Enter the email and code in Guardian Child mode, or let the child scan the QR " +
                            "for the code and type the email.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    qrBitmap?.let { bitmap ->
                        Spacer(Modifier.height(12.dp))
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Pairing QR code",
                            modifier = Modifier.size(220.dp).clip(RoundedCornerShape(16.dp))
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Waiting for the child phone… keep Guardian open on both phones. " +
                            "Connected devices appear under Devices automatically.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                val connected = devices.filter { it.paired && !it.revoked }
                if (connected.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("Connected devices", fontWeight = FontWeight.SemiBold)
                    connected.forEach { device ->
                        Text(
                            "• ${device.deviceName}" +
                                if (device.model.isNotBlank()) " (${device.model})" else "",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            SectionCard {
                Text("2. Disconnect code (parent PIN)", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "The child phone needs this 6-digit code to disconnect, switch " +
                        "mode, or change locked settings. Keep it private. Only a " +
                        "hashed copy syncs to the child phone. Generate a new code " +
                        "any time — the old one stops working.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(12.dp))
                SecondaryButton(
                    text = if (disconnectExpiry > 0L) "Generate new disconnect code"
                    else "Generate disconnect code",
                    onClick = { viewModel.generateDisconnectCode() },
                    modifier = Modifier.fillMaxWidth()
                )
                disconnectCode?.let { code ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        code.code.chunked(3).joinToString(" "),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = GuardianColors.Accent
                    )
                    Text(
                        "Write this down now — it is shown only here. Valid until " +
                            SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                                .format(Date(code.expiresAtMillis)) + ".",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                } ?: if (disconnectExpiry > 0L) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "A disconnect code is active until " +
                            SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                                .format(Date(disconnectExpiry)) +
                            ". Generate a new one if it was shared or forgotten.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else Unit
            }
            SectionCard {
                Text("3. Child settings (parent-controlled)", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "These apply on the child phone automatically. On the child " +
                        "phone they are locked — changing them there needs the " +
                        "disconnect code above. Anything left OFF still asks the " +
                        "child first with an Approve/Deny dialog, and every remote " +
                        "action shows a notification on the child phone.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                SettingToggleRow(
                    title = "Pause all remote features",
                    subtitle = "While ON, parent remote requests are blocked on the child phone",
                    checked = configValue("remotePaused", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("remotePaused", it) }
                )
                SettingToggleRow(
                    title = "Auto-approve screenshots",
                    subtitle = "Screenshot requests skip the Guardian dialog (Android still asks)",
                    checked = configValue("autoScreenshot", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("autoScreenshot", it) }
                )
                SettingToggleRow(
                    title = "Auto-approve photo/video requests",
                    subtitle = "The system camera opens directly; the child still takes the photo/video",
                    checked = configValue("autoPhotoVideo", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("autoPhotoVideo", it) }
                )
                SettingToggleRow(
                    title = "Gallery sharing",
                    subtitle = "Sync the gallery index and download requested files",
                    checked = configValue("gallerySharing", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("gallerySharing", it) }
                )
                SettingToggleRow(
                    title = "Flashlight control",
                    subtitle = "Turn the flashlight on/off without asking (notification shown)",
                    checked = configValue("flashlightControl", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("flashlightControl", it) }
                )
                SettingToggleRow(
                    title = "Open-app control",
                    subtitle = "Open apps on the child phone without asking (notification shown)",
                    checked = configValue("openAppControl", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("openAppControl", it) }
                )
                SettingToggleRow(
                    title = "Screen-share auto-accept",
                    subtitle = "Screen-share requests skip the Guardian dialog (Android still asks)",
                    checked = configValue("screenShareAuto", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("screenShareAuto", it) }
                )
                SettingToggleRow(
                    title = "Call auto-answer",
                    subtitle = "Calls answer automatically if microphone permission is granted",
                    checked = configValue("callAutoAnswer", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("callAutoAnswer", it) }
                )
                SettingToggleRow(
                    title = "Background connection",
                    subtitle = "Requests arrive instantly, even with the screen off " +
                        "(minimal silent notification stays visible, as Android requires)",
                    checked = configValue("backgroundConnection", true),
                    onCheckedChange = { viewModel.setRemoteConfigValue("backgroundConnection", it) }
                )
                SettingToggleRow(
                    title = "Website filter",
                    subtitle = "Visible DNS filter (VPN). Android still asks the child " +
                        "for VPN permission before it can run",
                    checked = configValue("filterVpnEnabled", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("filterVpnEnabled", it) }
                )
                SettingToggleRow(
                    title = "Location sharing",
                    subtitle = "Child phone shares its location with you",
                    checked = configValue("locationSharing", false),
                    onCheckedChange = { viewModel.setRemoteConfigValue("locationSharing", it) }
                )
                SettingToggleRow(
                    title = "Location history",
                    subtitle = "Save a location point about every 15 minutes while sharing is on",
                    checked = configValue("locationHistory", true),
                    onCheckedChange = { viewModel.setRemoteConfigValue("locationHistory", it) }
                )
            }
        }
    }
}

@Composable
fun DeviceOverviewScreen(
    viewModel: ParentViewModel,
    onBack: () -> Unit,
    navigate: (String) -> Unit = {}
) {
    val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val latestLocation by viewModel.latestLocation.collectAsStateWithLifecycle()
    val paired = devices.filter { it.paired && !it.revoked }
    val enrolled = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()
    val online = isDeviceOnline(enrolled)
    var showUnlink by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refreshDevice() }

    ScreenScaffold(title = "Device details", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusMessageCard(viewModel)
            if (enrolled == null) {
                SectionCard {
                    Text("No child device paired yet", fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Pair a child device to see its details here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    PremiumButton(
                        text = "Pair a device",
                        onClick = { navigate(Routes.PAIR) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(54.dp).background(
                                GuardianBlue.copy(alpha = 0.16f), RoundedCornerShape(16.dp)
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Smartphone, contentDescription = null,
                                tint = GuardianBlue, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(enrolled.deviceName, fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium)
                            Text(
                                enrolled.model.ifBlank { "Model unavailable" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GPill(
                            if (online) "ONLINE" else "OFFLINE",
                            if (online) GuardianColors.Success else GuardianColors.Danger
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    OverviewRow("Model", enrolled.model.ifBlank { "Unavailable" })
                    OverviewRow(
                        "Android version",
                        enrolled.androidVersion.ifBlank { "Unavailable" }
                    )
                    OverviewRow(
                        "Battery",
                        if (enrolled.batteryPercent > 0) "${enrolled.batteryPercent}%"
                        else "Unavailable"
                    )
                    OverviewRow("Network", enrolled.networkType.ifBlank { "Unavailable" })
                    OverviewRow(
                        "Internet",
                        if (rules.ruleValue("internet_pause") == "on") "Paused by parent"
                        else "On"
                    )
                    OverviewRow(
                        "Last sync",
                        Format.relativeTime(enrolled.lastSyncMillis, System.currentTimeMillis())
                    )
                    OverviewRow(
                        "Paired",
                        Format.relativeTime(enrolled.pairedAtMillis, System.currentTimeMillis())
                    )
                    OverviewRow(
                        "Location",
                        latestLocation?.let {
                            String.format(Locale.US, "%.5f, %.5f", it.latitude, it.longitude) +
                                " • ${Format.relativeTime(it.recordedAtMillis, System.currentTimeMillis())}"
                        } ?: "Unavailable"
                    )
                    Text(
                        "Live child-device details sync through Firebase when configured. " +
                            "Below is this phone's real status.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                GSectionHeader("Remote entry")
                SectionCard {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GToolItem("Commands", Icons.Outlined.Shield, GuardianColors.Accent) { navigate(Routes.COMMANDS) }
                        GToolItem("Call", Icons.Outlined.Call, GuardianColors.Success) { navigate(Routes.CALL) }
                        GToolItem("Screen Share", Icons.Outlined.Visibility, GuardianColors.Warning) { navigate(Routes.SCREEN_SHARE) }
                        GToolItem("Gallery", Icons.Outlined.PhotoLibrary, GuardianColors.SecondaryAccent) { navigate(Routes.GALLERY) }
                        GToolItem("Messages", Icons.Outlined.Send, GuardianBlue) { navigate(Routes.MESSAGES) }
                        GToolItem("Location", Icons.Outlined.LocationOn, GuardianColors.Danger) { navigate(Routes.LOCATION) }
                        GToolItem("Internet", Icons.Outlined.Wifi, GuardianColors.Success) { navigate(Routes.INTERNET) }
                        GToolItem("Screen Time", Icons.Outlined.AccessTime, GuardianBlue) { navigate(Routes.SCREEN_TIME) }
                        GToolItem("Apps", Icons.Outlined.Apps, GuardianColors.Accent) { navigate(Routes.APPS) }
                        GToolItem("Rewards", Icons.Outlined.CardGiftcard, GuardianColors.Warning) { navigate(Routes.REWARDS) }
                        GToolItem("Filter", Icons.Outlined.FilterAlt, GuardianColors.Danger) { navigate(Routes.FILTER) }
                    }
                }
                SecondaryButton(
                    text = "Unlink ${enrolled.deviceName}",
                    onClick = { showUnlink = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            info?.let { device ->
                BatteryCard(percent = device.batteryPercent)
                SectionCard {
                    Text("This phone", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    OverviewRow("Model", "${device.manufacturer} ${device.model}")
                    OverviewRow("Android version", device.androidVersion)
                    OverviewRow("Battery", "${device.batteryPercent}%${if (device.isCharging) " (charging)" else ""}")
                    OverviewRow(
                        "Storage free",
                        "${Format.bytes(device.storageFreeBytes)} of ${Format.bytes(device.storageTotalBytes)}"
                    )
                    OverviewRow("Network", device.networkType)
                    OverviewRow("Internet", if (device.isOnline) "Available" else "Not available")
                }
            }
            SectionCard {
                Text("Permissions on this phone", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Location: ${if (viewModel.hasLocationPermission) "granted" else "not granted"} • " +
                        "Usage access: ${if (viewModel.hasUsageAccess) "granted" else "not granted"}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PremiumButton(
                text = "Refresh device status",
                onClick = { viewModel.refreshDevice() },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Refresh
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showUnlink && enrolled != null) {
        com.guardian.core.designsystem.ConfirmationDialog(
            title = "Unlink device?",
            message = "${enrolled.deviceName} will be removed from Guardian Parent. " +
                "You can pair it again later with a new code.",
            confirmText = "Unlink",
            onConfirm = {
                viewModel.unlinkDevice(enrolled)
                showUnlink = false
                onBack()
            },
            onDismiss = { showUnlink = false }
        )
    }
}

@Composable
private fun OverviewRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun LocationScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val sharing by viewModel.locationSharingEnabled.collectAsStateWithLifecycle()
    val latest by viewModel.latestLocation.collectAsStateWithLifecycle()
    val history by viewModel.recentLocations.collectAsStateWithLifecycle()
    val retention by viewModel.locationRetentionDays.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    var permissionGranted by remember { mutableStateOf(viewModel.hasLocationPermission) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionGranted = result.values.any { it }
        if (permissionGranted) viewModel.refreshLocation()
    }

    ScreenScaffold(title = "Location", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Consent-based location sharing. The child device controls its own sharing toggle and " +
                    "Android permission; Guardian never bypasses them. The card below shows this phone's " +
                    "shared location; child locations appear here once Firebase sync is configured.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (statusMessage != null) {
                SectionCard { Text(statusMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            PermissionStatusCard(
                title = "Location permission",
                description = "Needed before any location can be shared from this phone.",
                granted = permissionGranted,
                onRequest = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            )
            SectionCard {
                SettingToggleRow(
                    title = "Share this phone's location",
                    subtitle = "When off, location is unavailable and nothing is shared.",
                    checked = sharing,
                    onCheckedChange = { viewModel.setLocationSharing(it) }
                )
            }
            LocationCard(
                sharingEnabled = sharing,
                latitude = latest?.latitude,
                longitude = latest?.longitude,
                updatedAtMillis = latest?.recordedAtMillis ?: 0L
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PremiumButton(
                    text = "Update location",
                    onClick = { viewModel.refreshLocation() },
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.LocationOn
                )
                SecondaryButton(
                    text = "Open in Maps",
                    onClick = {
                        val record = latest
                        if (record != null) {
                            val uri = Uri.parse("geo:${record.latitude},${record.longitude}?q=${record.latitude},${record.longitude}(Guardian)")
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            } catch (e: Exception) {
                                // No maps app installed; coordinates remain visible above.
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = latest != null
                )
            }
            SecondaryButton(
                text = "Request child location update",
                onClick = { viewModel.sendCommand("REQUEST_LOCATION", "Parent requested a location update") },
                modifier = Modifier.fillMaxWidth()
            )
            SectionCard {
                Text("History retention: $retention days", fontWeight = FontWeight.SemiBold)
                Slider(
                    value = retention.toFloat(),
                    onValueChange = { viewModel.setLocationRetention(it.toInt().coerceIn(1, 90)) },
                    valueRange = 1f..90f,
                    steps = 88
                )
                Text(
                    "Older location records are deleted automatically.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text("Location history", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            if (history.isEmpty()) {
                Text("No locations recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                history.forEach { record ->
                    SectionCard {
                        Text(
                            String.format("%.5f, %.5f", record.latitude, record.longitude),
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Accuracy ±${record.accuracyMeters.toInt()}m • " +
                                Format.relativeTime(record.recordedAtMillis, System.currentTimeMillis()),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ScreenTimeScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val weekUsage by viewModel.weekUsage.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val bedtime by viewModel.bedtime.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    var limitDraft by remember(dailyLimit) { mutableStateOf(dailyLimit.toFloat()) }
    var bedtimeDraft by remember(bedtime) { mutableStateOf(bedtime) }
    var editingSchedule by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { viewModel.refreshUsage() }

    val todayMinutes = todayUsage.sumOf { it.foregroundMillis } / 60000
    val extraMinutes = rules.ruleValue("extra_minutes").toIntOrNull() ?: 0
    val effectiveLimit = dailyLimit + extraMinutes
    val remaining = (effectiveLimit - todayMinutes).coerceAtLeast(0)
    val byDay = weekUsage.groupBy { it.dayStartMillis }
        .mapValues { (_, entries) -> entries.sumOf { it.foregroundMillis } / 60000 }
        .toSortedMap()
    val maxAppMinutes = todayUsage.maxOfOrNull { it.foregroundMillis / 60000 } ?: 0L

    ScreenScaffold(title = "Screen time", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Real UsageStats data from this phone. Child-device usage syncs here " +
                    "once Firebase is configured.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StatusMessageCard(viewModel)
            PermissionStatusCard(
                title = "Usage access",
                description = "Android requires you to grant Usage access in Settings before app usage can be read.",
                granted = viewModel.hasUsageAccess,
                onRequest = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    } catch (e: Exception) {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }
            )

            SectionCard {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                ) {
                    GProgressRing(
                        progress = if (effectiveLimit <= 0) 0f
                        else (todayMinutes.toFloat() / effectiveLimit).coerceIn(0f, 1f),
                        modifier = Modifier.size(180.dp),
                        color = if (todayMinutes >= effectiveLimit && effectiveLimit > 0) {
                            GuardianColors.Danger
                        } else GuardianBlue
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                if (todayUsage.isEmpty() && !viewModel.hasUsageAccess) {
                                    "Unavailable"
                                } else Format.durationMinutes(todayMinutes),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text("used today",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(
                            Modifier.weight(1f).background(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                                RoundedCornerShape(14.dp)
                            ).padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(Format.durationMinutes(remaining), fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium)
                            Text("remaining", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Column(
                            Modifier.weight(1f).background(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                                RoundedCornerShape(14.dp)
                            ).padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                Format.durationMinutes(effectiveLimit.toLong()),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                if (extraMinutes > 0) "limit incl. +$extraMinutes bonus"
                                else "daily limit",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    if (todayMinutes >= effectiveLimit && effectiveLimit > 0) {
                        Spacer(Modifier.height(10.dp))
                        GPill("DAILY LIMIT REACHED", GuardianColors.Danger)
                    }
                }
            }

            SectionCard {
                Text("Last 7 days", fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                if (byDay.isEmpty()) {
                    Text("No usage data yet. Grant usage access, then refresh.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    GBarChart(
                        values = byDay.values.toList(),
                        labels = byDay.keys.map {
                            SimpleDateFormat("EEE", Locale.getDefault()).format(Date(it))
                        }
                    )
                }
            }
            PremiumButton(
                text = "Refresh usage",
                onClick = { viewModel.refreshUsage() },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Refresh
            )

            GSectionHeader("Schedules")
            SectionCard {
                ScheduleRow(
                    icon = Icons.Outlined.MenuBook,
                    title = "Study time",
                    subtitle = "Focus time with limited apps",
                    ruleKey = "study_schedule",
                    rules = rules,
                    defaultRange = "16:00-18:00",
                    onToggle = { enabled, range ->
                        viewModel.setSchedule("study_schedule", enabled, range)
                    },
                    onEdit = { editingSchedule = "study_schedule" }
                )
                ScheduleRow(
                    icon = Icons.Outlined.Bedtime,
                    title = "Bedtime",
                    subtitle = "Device winds down for sleep",
                    ruleKey = "bedtime_schedule",
                    rules = rules,
                    defaultRange = "$bedtime-07:00",
                    onToggle = { enabled, range ->
                        viewModel.setSchedule("bedtime_schedule", enabled, range)
                    },
                    onEdit = { editingSchedule = "bedtime_schedule" }
                )
                ScheduleRow(
                    icon = Icons.Outlined.Schedule,
                    title = "Break time",
                    subtitle = "Scheduled break from screens",
                    ruleKey = "break_schedule",
                    rules = rules,
                    defaultRange = "12:30-13:00",
                    onToggle = { enabled, range ->
                        viewModel.setSchedule("break_schedule", enabled, range)
                    },
                    onEdit = { editingSchedule = "break_schedule" }
                )
                Text(
                    "Schedules are saved as safety rules and apply on the child " +
                        "device at its next sync. They are always visible there.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            SectionCard {
                Text("Daily limit: ${Format.durationMinutes(limitDraft.toLong())}",
                    fontWeight = FontWeight.SemiBold)
                Slider(
                    value = limitDraft,
                    onValueChange = { limitDraft = it },
                    onValueChangeFinished = { viewModel.setDailyLimit(limitDraft.toInt()) },
                    valueRange = 30f..720f,
                    steps = 45
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = bedtimeDraft,
                    onValueChange = { bedtimeDraft = it.take(5) },
                    label = { Text("Bedtime (HH:mm)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Save bedtime",
                    onClick = { viewModel.setBedtime(bedtimeDraft) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Break reminders every 45 minutes are part of the safety rules " +
                        "and can be sent from Remote commands.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            GSectionHeader("Apps today")
            if (todayUsage.isEmpty()) {
                SectionCard {
                    Text("No app usage recorded today yet.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                SectionCard {
                    todayUsage.sortedByDescending { it.foregroundMillis }.forEach { usage ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(packageName = usage.packageName)
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.weight(1f)) {
                                GAppUsageRow(
                                    label = usage.appLabel.ifBlank { usage.packageName },
                                    minutes = usage.foregroundMillis / 60000,
                                    maxMinutes = maxAppMinutes,
                                    subtitle = usage.packageName
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    editingSchedule?.let { key ->
        val titles = mapOf(
            "study_schedule" to "Study time",
            "bedtime_schedule" to "Bedtime",
            "break_schedule" to "Break time"
        )
        val defaults = mapOf(
            "study_schedule" to "16:00-18:00",
            "bedtime_schedule" to "$bedtime-07:00",
            "break_schedule" to "12:30-13:00"
        )
        TimeRangeDialog(
            title = titles[key] ?: "Schedule",
            initialRange = rules.ruleValue(key).ifBlank { defaults[key] ?: "21:00-07:00" },
            onDismiss = { editingSchedule = null },
            onSave = { range ->
                viewModel.setSchedule(key, true, range)
                editingSchedule = null
            }
        )
    }
}

@Composable
private fun ScheduleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    ruleKey: String,
    rules: List<com.guardian.core.data.SafetyRule>,
    defaultRange: String,
    onToggle: (Boolean, String) -> Unit,
    onEdit: () -> Unit
) {
    val rule = rules.rule(ruleKey)
    val enabled = rule?.enabled == true
    val range = rule?.value?.takeIf { it.contains("-") } ?: defaultRange
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).background(
                GuardianBlue.copy(alpha = 0.15f), RoundedCornerShape(13.dp)
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = GuardianBlue, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clickable { onEdit() }) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
            Text(
                if (enabled) range else "Off • tap to set hours",
                color = if (enabled) GuardianBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        Switch(checked = enabled, onCheckedChange = { onToggle(it, range) })
    }
}

@Composable
fun AppIcon(packageName: String, sizeDp: Int = 40) {
    val context = LocalContext.current
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                try {
                    setImageDrawable(ctx.packageManager.getApplicationIcon(packageName))
                } catch (e: Exception) {
                    setImageResource(android.R.drawable.sym_def_app_icon)
                }
                contentDescription = packageName
            }
        },
        modifier = Modifier.size(sizeDp.dp)
    )
}

@Composable
fun AppsScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val apps by viewModel.installedApps.collectAsStateWithLifecycle()
    val childApps by viewModel.syncedApps.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val usageByPackage = todayUsage.associateBy { it.packageName }
    val restrictedPackages = rules.filter { it.ruleKey.startsWith("app_") && it.enabled }
        .map { it.value }.toSet()
    val appBlocks = parseAppBlocks(rules.ruleValue("app_block"))
    var scheduleTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshInstalledApps()
        viewModel.refreshUsage()
    }

    fun statusFor(packageName: String, known: Boolean): Pair<String, androidx.compose.ui.graphics.Color> =
        when {
            packageName in restrictedPackages -> "RESTRICTED" to GuardianColors.Danger
            packageName in appBlocks -> "SCHEDULED" to GuardianColors.Warning
            known -> "ALLOWED" to GuardianColors.Success
            else -> "UNAVAILABLE" to GuardianColors.Warning
        }

    ScreenScaffold(title = "Apps", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusMessageCard(viewModel)

            GSectionHeader("Apps on child device")
            Text(
                "\"Open on child\" asks the child phone to open that app. " +
                    "If auto-approve is off, it waits in Approvals on the child phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            if (childApps.isEmpty()) {
                SectionCard {
                    GPill("UNAVAILABLE", GuardianColors.Warning)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "No child apps synced yet. Open Guardian on the child " +
                            "phone (paired with your email + code), or request a sync.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(
                        text = "Request app sync",
                        onClick = {
                            viewModel.sendCommand("REQUEST_SYNC", "Parent requested an app sync")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                childApps.sortedBy { it.label.lowercase() }.forEach { app ->
                    val (status, color) = statusFor(app.packageName, known = true)
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(app.label.ifBlank { app.packageName },
                                    fontWeight = FontWeight.SemiBold)
                                Text(
                                    app.packageName,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                appBlocks[app.packageName]?.let { range ->
                                    Text("Blocked $range",
                                        color = GuardianColors.Warning,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold)
                                }
                            }
                            GPill(status, color)
                        }
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton(
                            text = "Open on child",
                            onClick = { viewModel.openChildApp(app.packageName, app.label) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        SettingToggleRow(
                            title = "Restrict this app",
                            subtitle = "Age-appropriate restriction rule for the child device",
                            checked = app.packageName in restrictedPackages,
                            onCheckedChange = {
                                viewModel.setAppRestricted(app.packageName, app.label, it)
                            }
                        )
                        SettingToggleRow(
                            title = "Scheduled block",
                            subtitle = appBlocks[app.packageName]?.let { "Blocked $it daily" }
                                ?: "Block during chosen hours",
                            checked = app.packageName in appBlocks,
                            onCheckedChange = { on ->
                                if (on) {
                                    scheduleTarget = app.packageName to app.label
                                } else {
                                    viewModel.setAppBlock(app.packageName, app.label, null)
                                }
                            }
                        )
                    }
                }
                SecondaryButton(
                    text = "Request app sync",
                    onClick = {
                        viewModel.sendCommand("REQUEST_SYNC", "Parent requested an app sync")
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            GSectionHeader("Apps on this phone")
            Text(
                "Launcher apps on this phone with today's usage. Marking an app " +
                    "restricted saves a safety rule; enforcement on the child device " +
                    "uses Android's supported parental-control mechanisms. Guardian " +
                    "never silently installs, uninstalls or modifies apps. " +
                    "\"Open on child\" also works from here if the same app exists " +
                    "on the child device.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (apps.isEmpty()) {
                SectionCard {
                    Text("Loading installed apps…",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                apps.forEach { app ->
                    val usage = usageByPackage[app.packageName]
                    val (status, color) = statusFor(app.packageName, known = true)
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(packageName = app.packageName)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(app.label, fontWeight = FontWeight.SemiBold)
                                Text(
                                    app.packageName,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    if (usage != null) {
                                        "Today: ${Format.durationMillis(usage.foregroundMillis)} • last used " +
                                            Format.relativeTime(
                                                usage.lastUsedMillis, System.currentTimeMillis()
                                            )
                                    } else {
                                        "Not used today"
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                appBlocks[app.packageName]?.let { range ->
                                    Text("Blocked $range",
                                        color = GuardianColors.Warning,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold)
                                }
                            }
                            GPill(status, color)
                        }
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton(
                            text = "Open on child",
                            onClick = { viewModel.openChildApp(app.packageName, app.label) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        SettingToggleRow(
                            title = "Restrict this app",
                            subtitle = "Age-appropriate restriction rule for the child device",
                            checked = app.packageName in restrictedPackages,
                            onCheckedChange = {
                                viewModel.setAppRestricted(app.packageName, app.label, it)
                            }
                        )
                        SettingToggleRow(
                            title = "Scheduled block",
                            subtitle = appBlocks[app.packageName]?.let { "Blocked $it daily" }
                                ?: "Block during chosen hours",
                            checked = app.packageName in appBlocks,
                            onCheckedChange = { on ->
                                if (on) {
                                    scheduleTarget = app.packageName to app.label
                                } else {
                                    viewModel.setAppBlock(app.packageName, app.label, null)
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    scheduleTarget?.let { (packageName, label) ->
        TimeRangeDialog(
            title = "Block $label",
            initialRange = appBlocks[packageName] ?: "21:00-07:00",
            onDismiss = { scheduleTarget = null },
            onSave = { range ->
                viewModel.setAppBlock(packageName, label, range)
                scheduleTarget = null
            }
        )
    }
}
