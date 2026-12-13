package com.guardian.parental.ui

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.ActivityChart
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.designsystem.DeviceConnectionStatus
import com.guardian.core.designsystem.DeviceListItem
import com.guardian.core.designsystem.DeviceStatusCard
import com.guardian.core.designsystem.EmptyState
import com.guardian.core.designsystem.FeatureGrid
import com.guardian.core.designsystem.FeatureItem
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.LocationCard
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.StatCard
import com.guardian.core.logic.Format
import com.guardian.parental.viewmodel.ParentViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun connectionStatus(
    isOnline: Boolean,
    pendingSync: Int,
    hasPermissionIssue: Boolean
): DeviceConnectionStatus = when {
    hasPermissionIssue -> DeviceConnectionStatus.PERMISSION_REQUIRED
    !isOnline -> DeviceConnectionStatus.OFFLINE
    pendingSync > 0 -> DeviceConnectionStatus.SYNCING
    else -> DeviceConnectionStatus.ONLINE
}

@Composable
fun DashboardScreen(viewModel: ParentViewModel, navigate: (String) -> Unit) {
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val latestLocation by viewModel.latestLocation.collectAsStateWithLifecycle()
    val locationSharing by viewModel.locationSharingEnabled.collectAsStateWithLifecycle()
    val lastSync by viewModel.lastSyncMillis.collectAsStateWithLifecycle()
    val pending by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val sessionName by viewModel.sessionName.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val remoteToggles by viewModel.remoteToggles.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshDevice()
        viewModel.refreshUsage()
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GuardianLogo(sizeDp = 44)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Welcome${if (!sessionName.isNullOrBlank()) ", $sessionName" else ""}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text("Guardian Parent", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { navigate(Routes.ALERTS) }) {
                Icon(Icons.Filled.Notifications, contentDescription = "Notifications")
            }
            IconButton(onClick = { navigate(Routes.SETTINGS) }) {
                Icon(Icons.Filled.Settings, contentDescription = "Settings")
            }
            IconButton(onClick = { navigate(Routes.SETTINGS) }) {
                Icon(Icons.Filled.Person, contentDescription = "Profile")
            }
        }

        if (statusMessage != null) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(statusMessage!!, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { viewModel.clearStatusMessage() }) { Text("Dismiss") }
                }
            }
        }

        val enrolled = devices.firstOrNull { it.paired && !it.revoked }
        if (enrolled == null) {
            SectionCard {
                Text("No child device paired yet", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pair a child device with a temporary code or QR. Pairing needs approval on both devices.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                PremiumButton(
                    text = "Pair a device",
                    onClick = { navigate(Routes.PAIR) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Link
                )
            }
        } else {
            DeviceStatusCard(
                deviceName = enrolled.deviceName,
                model = enrolled.model,
                status = connectionStatus(
                    isOnline = info?.isOnline == true,
                    pendingSync = pending,
                    hasPermissionIssue = false
                ),
                batteryPercent = enrolled.batteryPercent,
                networkType = enrolled.networkType,
                lastSyncMillis = enrolled.lastSyncMillis,
                onClick = { navigate(Routes.DEVICE_OVERVIEW) }
            )
        }

        val todayMinutes = todayUsage.sumOf { it.foregroundMillis } / 60000
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                title = "Battery (this phone)",
                value = "${info?.batteryPercent ?: 0}%",
                subtitle = info?.networkType ?: "Unknown network",
                icon = Icons.Filled.Bolt,
                modifier = Modifier.weight(1f),
                onClick = { navigate(Routes.DEVICE_OVERVIEW) }
            )
            StatCard(
                title = "Screen time today",
                value = Format.durationMinutes(todayMinutes),
                subtitle = if (viewModel.hasUsageAccess) "This device, real usage" else "Grant usage access",
                icon = Icons.Filled.AccessTime,
                modifier = Modifier.weight(1f),
                onClick = { navigate(Routes.SCREEN_TIME) }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                title = "App usage",
                value = "${todayUsage.size} apps",
                subtitle = "Used today",
                icon = Icons.Filled.Apps,
                modifier = Modifier.weight(1f),
                onClick = { navigate(Routes.APPS) }
            )
            StatCard(
                title = "Last sync",
                value = Format.relativeTime(lastSync, System.currentTimeMillis()),
                subtitle = if (pending > 0) "$pending event(s) queued" else "Nothing queued",
                icon = Icons.Filled.Refresh,
                modifier = Modifier.weight(1f),
                onClick = { navigate(Routes.CONNECTION) }
            )
        }

        LocationCard(
            sharingEnabled = locationSharing,
            latitude = latestLocation?.latitude,
            longitude = latestLocation?.longitude,
            updatedAtMillis = latestLocation?.recordedAtMillis ?: 0L,
            onClick = { navigate(Routes.LOCATION) }
        )

        Text("Quick actions on child device", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        SectionCard {
            Text(
                "Every action is visible on the child device. Flashlight, alert sound, message, " +
                    "location, status and gallery work in the background with the screen off. " +
                    "Calls, screenshot, photo, video and screen share wake the phone so Android " +
                    "can show its permission/camera screen (unlock may be needed). " +
                    "Results (screenshot, photo, video) appear in Remote commands history.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    text = "Flashlight on",
                    onClick = { viewModel.flashlight(true) },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Flashlight off",
                    onClick = { viewModel.flashlight(false) },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    text = "Screenshot",
                    onClick = { viewModel.requestScreenshot() },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Photo",
                    onClick = { viewModel.requestPhoto() },
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    text = "Video",
                    onClick = { viewModel.requestVideo() },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Gallery",
                    onClick = { navigate(Routes.GALLERY) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text("Child remote features", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        SectionCard {
            Text(
                "Standing consent toggles set on the child device. Only the child device " +
                    "can change them; when auto-approve is off, each request must be " +
                    "approved on the child's phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            if (remoteToggles.isEmpty()) {
                Text(
                    "Toggle status unknown. Open Guardian Child once to sync toggle status.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                listOf(
                    "remotePaused" to "Remote features paused",
                    "autoScreenshot" to "Auto-approve screenshots",
                    "autoPhotoVideo" to "Auto-approve photo/video",
                    "gallerySharing" to "Gallery sharing",
                    "flashlightControl" to "Flashlight control",
                    "openAppControl" to "Open-app control",
                    "screenShareAuto" to "Auto-approve screen sharing",
                    "callAutoAnswer" to "Auto-answer calls"
                ).forEach { (key, label) ->
                    val on = remoteToggles[key] == true
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, Modifier.weight(1f))
                        Text(
                            if (on) "On" else "Off",
                            color = if (on) {
                                if (key == "remotePaused") GuardianColors.Danger
                                else GuardianColors.Success
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        Text("Safety tools", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        FeatureGrid(
            items = listOf(
                FeatureItem("Location", Icons.Filled.LocationOn) { navigate(Routes.LOCATION) },
                FeatureItem("Screen time", Icons.Filled.AccessTime) { navigate(Routes.SCREEN_TIME) },
                FeatureItem("Apps", Icons.Filled.Apps) { navigate(Routes.APPS) },
                FeatureItem("Messages", Icons.Filled.Send) { navigate(Routes.MESSAGES) },
                FeatureItem("Commands", Icons.Filled.Shield) { navigate(Routes.COMMANDS) },
                FeatureItem("Files", Icons.Filled.Folder) { navigate(Routes.FILES) },
                FeatureItem("Screen share", Icons.Filled.Visibility) { navigate(Routes.SCREEN_SHARE) },
                FeatureItem("Call", Icons.Filled.Call) { navigate(Routes.CALL) },
                FeatureItem("Vault", Icons.Filled.Lock) { navigate(Routes.VAULT) },
                FeatureItem("Gallery", Icons.Filled.PhotoLibrary) { navigate(Routes.GALLERY) }
            )
        )
        Text(
            viewModel.firebaseStatus,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun DevicesScreen(viewModel: ParentViewModel, navigate: (String) -> Unit) {
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
    val pending by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    var deviceToRemove by remember { mutableStateOf<com.guardian.core.data.PairedDevice?>(null) }
    var deviceToRevoke by remember { mutableStateOf<com.guardian.core.data.PairedDevice?>(null) }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Devices, contentDescription = null, tint = GuardianColors.Accent)
            Spacer(Modifier.width(8.dp))
            Text("Connected devices", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        PremiumButton(
            text = "Pair new device",
            onClick = { navigate(Routes.PAIR) },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Filled.Link
        )
        if (devices.isEmpty()) {
            EmptyState(
                "No devices yet",
                "Pair a child device to see it here. Pairing requires approval on both devices and codes expire in 10 minutes."
            )
        } else {
            devices.forEach { device ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DeviceListItem(
                        name = device.deviceName,
                        subtitle = "${device.model} • Battery ${device.batteryPercent}% • ${device.networkType}" +
                            if (device.revoked) " • Revoked" else "",
                        status = if (device.revoked) {
                            DeviceConnectionStatus.OFFLINE
                        } else {
                            connectionStatus(info?.isOnline == true, pending, false)
                        },
                        onClick = { navigate(Routes.DEVICE_OVERVIEW) }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { deviceToRevoke = device }) { Text("Revoke access") }
                        TextButton(onClick = { deviceToRemove = device }) {
                            Text("Remove device", color = GuardianColors.Danger)
                        }
                    }
                }
            }
        }
    }

    deviceToRemove?.let { device ->
        ConfirmationDialog(
            title = "Remove device?",
            message = "${device.deviceName} will be removed from Guardian Parent.",
            confirmText = "Remove",
            onConfirm = {
                viewModel.removeDevice(device)
                deviceToRemove = null
            },
            onDismiss = { deviceToRemove = null }
        )
    }
    deviceToRevoke?.let { device ->
        ConfirmationDialog(
            title = "Revoke access?",
            message = "${device.deviceName} will immediately lose access and stop syncing.",
            confirmText = "Revoke",
            onConfirm = {
                viewModel.revokeDevice(device)
                deviceToRevoke = null
            },
            onDismiss = { deviceToRevoke = null }
        )
    }
}

@Composable
fun ActivityScreen(viewModel: ParentViewModel, navigate: (String) -> Unit) {
    val weekUsage by viewModel.weekUsage.collectAsStateWithLifecycle()
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refreshUsage() }

    val byDay = weekUsage.groupBy { it.dayStartMillis }
        .mapValues { (_, entries) -> entries.sumOf { it.foregroundMillis } / 60000 }
        .toSortedMap()
    val labels = byDay.keys.map {
        SimpleDateFormat("EEE", Locale.getDefault()).format(Date(it))
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Activity", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SectionCard {
            Text("Screen time, last 7 days (this device)", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Daily limit: ${Format.durationMinutes(dailyLimit.toLong())}. " +
                    if (viewModel.hasUsageAccess) "Real UsageStats data." else "Grant usage access to see real data.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            if (byDay.isEmpty()) {
                Text("No usage data yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ActivityChart(values = byDay.values.toList(), labels = labels)
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { navigate(Routes.SCREEN_TIME) }) { Text("Open screen time") }
        }
        SectionCard {
            Text("Recent remote commands", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            if (commands.isEmpty()) {
                Text("No commands sent yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                commands.take(8).forEach { command ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(command.type, fontWeight = FontWeight.SemiBold)
                            Text(
                                command.payload.ifBlank { "—" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            command.status,
                            color = when (command.status) {
                                "Completed" -> GuardianColors.Success
                                "Failed" -> GuardianColors.Danger
                                else -> GuardianColors.Warning
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            TextButton(onClick = { navigate(Routes.COMMANDS) }) { Text("Open remote commands") }
        }
    }
}

@Composable
fun AlertsScreen(viewModel: ParentViewModel) {
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Alerts",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (alerts.any { !it.read }) {
                TextButton(onClick = { viewModel.markAllAlertsRead() }) { Text("Mark all read") }
            }
        }
        Text(
            "Guardian alerts only: SOS, battery, location sharing, screen time, sync and safety. " +
                "Guardian never intercepts notifications from other apps.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        if (alerts.isEmpty()) {
            EmptyState("No alerts", "Safety alerts from Guardian will appear here.")
        } else {
            alerts.forEach { alert ->
                SectionCard(onClick = { viewModel.markAlertRead(alert.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Notifications,
                            contentDescription = null,
                            tint = if (alert.type == "SOS") GuardianColors.Danger else GuardianColors.Accent,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                alert.title,
                                fontWeight = if (alert.read) FontWeight.Normal else FontWeight.Bold
                            )
                            Text(alert.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${alert.type} • ${Format.relativeTime(alert.createdAtMillis, System.currentTimeMillis())}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        if (!alert.read) {
                            Text("NEW", color = GuardianColors.SecondaryAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
