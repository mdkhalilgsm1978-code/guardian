package com.guardian.parental.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.PairedDevice
import com.guardian.core.designsystem.DeviceConnectionStatus
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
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
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val weekUsage by viewModel.weekUsage.collectAsStateWithLifecycle()
    val syncedApps by viewModel.syncedApps.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val latestLocation by viewModel.latestLocation.collectAsStateWithLifecycle()
    val sessionName by viewModel.sessionName.collectAsStateWithLifecycle()
    val parentPhoto by viewModel.parentProfilePhoto.collectAsStateWithLifecycle()
    val childProfiles by viewModel.childProfiles.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val remoteToggles by viewModel.remoteToggles.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refreshUsage() }

    val paired = devices.filter { it.paired && !it.revoked }
    val enrolled = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()
    val online = isDeviceOnline(enrolled)
    val unread = alerts.count { !it.read }
    val todayMinutes = todayUsage.sumOf { it.foregroundMillis } / 60000
    val extraMinutes = rules.ruleValue("extra_minutes").toIntOrNull() ?: 0
    val effectiveLimit = dailyLimit + extraMinutes
    val internetPaused = rules.ruleValue("internet_pause") == "on"
    val mostUsed = todayUsage.maxByOrNull { it.foregroundMillis }
    var cameraChoice by remember { mutableStateOf<String?>(null) }
    var showScreenTimeSheet by remember { mutableStateOf(false) }
    val report = viewModel.weeklyReport
    val dayLabels = report.dailyMinutes.map {
        SimpleDateFormat("EEE", Locale.getDefault()).format(Date(it.first))
    }

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: logo + bell/avatar row, then the parent name on
        // its own full line, greeting below it.
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GuardianLogo(sizeDp = 44)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { navigate(Routes.NOTIFICATIONS) }) {
                    BadgedBox(badge = {
                        if (unread > 0) {
                            Badge(containerColor = GuardianBlue, contentColor = Color.White) {
                                Text(unread.toString())
                            }
                        }
                    }) {
                        Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                    }
                }
                Box(Modifier.clickable { navigate(Routes.PROFILE) }) {
                    ProfileAvatar(sessionName, parentPhoto, sizeDp = 40)
                }
            }
            Text(
                sessionName?.takeIf { it.isNotBlank() } ?: "Parent",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                greetingForHour(lang),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        StatusMessageCard(viewModel)

        // In-app update banner (only when a newer release exists).
        UpdateBanner(viewModel, onOpenUpdate = { navigate(Routes.APP_UPDATE) })

        if (enrolled == null) {
            if (devices.isEmpty()) {
                FirstRunWelcome(onPair = { navigate(Routes.PAIR) })
            } else {
                SectionCard {
                    Text("No device connected", fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    PremiumButton(
                        text = "Pair a device",
                        onClick = { navigate(Routes.PAIR) },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Rounded.Link
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            return@Column
        }

        // Connected child device.
        GSectionHeader(
            tr(lang, "connected_child_device", "Connected Child Device", "সংযুক্ত শিশুর ডিভাইস")
        )
        if (enrolled == null) {
            SectionCard {
                Text("No device connected", fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                PremiumButton(
                    text = "Pair a device",
                    onClick = { navigate(Routes.PAIR) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.Link
                )
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth().clickable { navigate(Routes.DEVICE_OVERVIEW) },
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val childProfile = childProfiles[enrolled.deviceId]
                        if (childProfile != null &&
                            (childProfile.first.isNotBlank() ||
                                childProfile.second.isNotBlank())
                        ) {
                            ProfileAvatar(
                                childProfile.first.ifBlank { enrolled.deviceName },
                                childProfile.second.ifBlank { null },
                                sizeDp = 54
                            )
                        } else Box(
                            Modifier.size(54.dp).background(
                                Brush.linearGradient(listOf(GuardianBlue, GuardianColors.Accent)),
                                RoundedCornerShape(16.dp)
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Smartphone, contentDescription = null,
                                tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                childProfiles[enrolled.deviceId]?.first
                                    ?.takeIf { it.isNotBlank() }
                                    ?: enrolled.deviceName,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                enrolled.model.ifBlank { "Model unavailable" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        GPill(
                            if (online) "ONLINE" else "OFFLINE",
                            if (online) GuardianColors.Success else GuardianColors.Danger
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DeviceFact(
                            Icons.Rounded.Bolt, "Battery",
                            if (enrolled.batteryPercent > 0) "${enrolled.batteryPercent}%"
                            else "Unknown",
                            Modifier.weight(1f)
                        )
                        DeviceFact(
                            Icons.Rounded.Wifi, "Network",
                            enrolled.networkType.ifBlank { "Unknown" },
                            Modifier.weight(1f)
                        )
                        DeviceFact(
                            Icons.Rounded.Sync, "Last sync",
                            Format.relativeTime(
                                enrolled.lastSyncMillis,
                                System.currentTimeMillis()
                            ),
                            Modifier.weight(1f)
                        )
                    }
                    SecondaryButton(
                        text = tr(lang, "view_details", "View Details", "বিস্তারিত দেখুন"),
                        onClick = { navigate(Routes.DEVICE_OVERVIEW) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Quick controls.
        GSectionHeader(tr(lang, "dashboard_quick_controls", "Quick Controls", "দ্রুত নিয়ন্ত্রণ"))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GQuickCard(
                    title = tr(lang, "internet", "Internet", "ইন্টারনেট"),
                    subtitle = if (enrolled == null) "Unknown" else if (internetPaused) "Paused" else "On",
                    icon = if (internetPaused) Icons.Rounded.WifiOff else Icons.Rounded.Wifi,
                    color = if (internetPaused) GuardianColors.Warning else GuardianColors.Success,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.INTERNET) }
                GQuickCard(
                    title = tr(lang, "nav_screen_time", "Screen Time", "স্ক্রিন টাইম"),
                    subtitle = "${Format.durationMinutes(todayMinutes)} of " +
                        Format.durationMinutes(effectiveLimit.toLong()) + " today",
                    icon = Icons.Rounded.AccessTime,
                    color = GuardianBlue,
                    modifier = Modifier.weight(1f)
                ) { showScreenTimeSheet = true }
                GQuickCard(
                    title = tr(lang, "nav_apps", "Apps", "অ্যাপস"),
                    subtitle = if (enrolled == null) "Unknown"
                    else "${syncedApps.size} apps",
                    icon = Icons.Rounded.Apps,
                    color = GuardianColors.Accent,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.APPS) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GQuickCard(
                    title = tr(lang, "device", "Device", "ডিভাইস"),
                    subtitle = enrolled?.let {
                        if (online) "Online" else "Offline"
                    } ?: "Not connected",
                    icon = Icons.Rounded.Devices,
                    color = GuardianColors.SecondaryAccent,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.DEVICES) }
                GQuickCard(
                    title = tr(lang, "safety", "Safety", "নিরাপত্তা"),
                    subtitle = latestLocation?.let {
                        Format.relativeTime(it.recordedAtMillis, System.currentTimeMillis())
                    } ?: "Unknown",
                    icon = Icons.Rounded.LocationOn,
                    color = GuardianColors.Danger,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.LOCATION) }
                GQuickCard(
                    title = tr(lang, "nav_reports", "Reports", "রিপোর্ট"),
                    subtitle = "Week: ${Format.durationMinutes(report.weekTotalMinutes)}",
                    icon = Icons.Rounded.BarChart,
                    color = GuardianColors.Warning,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.REPORTS) }
            }
        }

        // Activity overview.
        GSectionHeader(
            tr(lang, "activity_overview", "Activity Overview", "কার্যকলাপের সারসংক্ষেপ")
        )
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Screen time today", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (todayUsage.isEmpty() && !viewModel.hasUsageAccess) "Unknown"
                        else Format.durationMinutes(todayMinutes),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Limit ${Format.durationMinutes(effectiveLimit.toLong())}" +
                            if (extraMinutes > 0) " (incl. +$extraMinutes bonus)" else "" +
                            " • " + Format.durationMinutes(
                                (effectiveLimit - todayMinutes).coerceAtLeast(0)
                            ) + " left",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                GProgressRing(
                    progress = if (effectiveLimit <= 0) 0f
                    else (todayMinutes.toFloat() / effectiveLimit).coerceIn(0f, 1f),
                    modifier = Modifier.size(92.dp),
                    color = if (todayMinutes >= effectiveLimit && effectiveLimit > 0) {
                        GuardianColors.Danger
                    } else GuardianBlue
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (effectiveLimit <= 0) "—"
                            else "${(todayMinutes * 100 / effectiveLimit).coerceIn(0, 999)}%",
                            fontWeight = FontWeight.Bold
                        )
                        Text("of limit", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = {
                    if (effectiveLimit <= 0) 0f
                    else (todayMinutes.toFloat() / effectiveLimit).coerceIn(0f, 1f)
                },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                color = GuardianBlue
            )
            Spacer(Modifier.height(12.dp))
            if (mostUsed != null && mostUsed.foregroundMillis > 0) {
                GAppUsageRow(
                    label = "Most used: ${mostUsed.appLabel.ifBlank { mostUsed.packageName }}",
                    minutes = mostUsed.foregroundMillis / 60000,
                    maxMinutes = todayMinutes.coerceAtLeast(1),
                    subtitle = mostUsed.packageName
                )
            } else {
                Text(
                    "No usage yet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (report.dailyMinutes.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Last 7 days", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                GBarChart(values = report.dailyMinutes.map { it.second }, labels = dayLabels)
            }
        }

        // Recent alerts.
        GSectionHeader(
            tr(lang, "recent_alerts", "Recent Alerts", "সাম্প্রতিক সতর্কতা")
        )
        if (alerts.isEmpty()) {
            SectionCard {
                Text("No alerts", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            alerts.take(3).forEach { alert ->
                SectionCard(onClick = { navigate(Routes.NOTIFICATIONS) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(42.dp).background(
                                alertColor(alert.type).copy(alpha = 0.15f), RoundedCornerShape(14.dp)
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(alertIcon(alert.type), contentDescription = alert.type,
                                tint = alertColor(alert.type), modifier = Modifier.size(21.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(alert.title,
                                fontWeight = if (alert.read) FontWeight.Normal else FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${alert.type} • ${Format.relativeTime(alert.createdAtMillis, System.currentTimeMillis())}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (!alert.read) {
                            Box(Modifier.size(9.dp).background(GuardianBlue, CircleShape))
                        }
                    }
                }
            }
        }

        // More tools.
        GSectionHeader(tr(lang, "more_tools", "More Tools", "আরও টুলস"))
        SectionCard {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GToolItem("Children", Icons.Rounded.People, GuardianBlue) { navigate(Routes.CHILDREN) }
                GToolItem("Activity", Icons.Rounded.History, GuardianColors.Accent) { navigate(Routes.ACTIVITY) }
                GToolItem("Shared", Icons.Rounded.FolderShared, GuardianColors.SecondaryAccent) { navigate(Routes.FOLDER) }
                GToolItem("Messages", Icons.Rounded.Send, GuardianBlue) { navigate(Routes.MESSAGES) }
                GToolItem("Commands", Icons.Rounded.Shield, GuardianColors.Accent) { navigate(Routes.COMMANDS) }
                GToolItem("Gallery", Icons.Rounded.PhotoLibrary, GuardianColors.SecondaryAccent) { navigate(Routes.GALLERY) }
                GToolItem("Screen Share", Icons.Rounded.Visibility, GuardianColors.Warning) { navigate(Routes.SCREEN_SHARE) }
                GToolItem("Call", Icons.Rounded.Call, GuardianColors.Success) { navigate(Routes.CALL) }
                GToolItem("Files", Icons.Rounded.Folder, GuardianBlue) { navigate(Routes.FILES) }
                GToolItem("Vault", Icons.Rounded.Lock, GuardianColors.Accent) { navigate(Routes.VAULT) }
                GToolItem("Rewards", Icons.Rounded.CardGiftcard, GuardianColors.Warning) { navigate(Routes.REWARDS) }
                GToolItem("Filter", Icons.Rounded.FilterAlt, GuardianColors.Danger) { navigate(Routes.FILTER) }
                if (enrolled != null) {
                    GToolItem("Pair", Icons.Rounded.Link, GuardianColors.SecondaryAccent) { navigate(Routes.PAIR) }
                }
            }
        }

        // Quick actions: disabled until a connected device is online.
        GSectionHeader("Quick actions")
        if (enrolled != null && !online) {
            DeviceGateCard(viewModel)
        }
        SectionCard {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    "Flashlight on", { viewModel.flashlight(true) },
                    Modifier.weight(1f), enabled = online
                )
                SecondaryButton(
                    "Flashlight off", { viewModel.flashlight(false) },
                    Modifier.weight(1f), enabled = online
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    "Screenshot", { viewModel.requestScreenshot() },
                    Modifier.weight(1f), enabled = online
                )
                SecondaryButton(
                    "Photo", { cameraChoice = "photo" },
                    Modifier.weight(1f), enabled = online
                )
            }
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                "Video", { cameraChoice = "video" },
                Modifier.fillMaxWidth(), enabled = online
            )
        }

        // Remote features (read-only). No device connected: all unknown.
        GSectionHeader("Remote features")
        SectionCard {
            if (enrolled == null || remoteToggles.isEmpty()) {
                listOf(
                    "Screenshots", "Photo/video", "Gallery", "Flashlight",
                    "Open app", "Screen share", "Calls"
                ).forEach { label ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        GPill("UNKNOWN", MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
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
                        GPill(
                            if (on) "ON" else "OFF",
                            when {
                                on && key == "remotePaused" -> GuardianColors.Danger
                                on -> GuardianColors.Success
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    if (showScreenTimeSheet) {
        ScreenTimeSheet(
            viewModel = viewModel,
            onOpenFull = {
                showScreenTimeSheet = false
                navigate(Routes.SCREEN_TIME)
            },
            onDismiss = { showScreenTimeSheet = false }
        )
    }

    cameraChoice?.let { kind ->
        CameraChoiceDialog(
            title = if (kind == "photo") "Photo" else "Video",
            onDismiss = { cameraChoice = null },
            onChoose = { camera ->
                if (kind == "photo") viewModel.requestPhoto(camera)
                else viewModel.requestVideo(camera)
                cameraChoice = null
            }
        )
    }
}

@Composable
private fun DeviceFact(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.background(
            MaterialTheme.colorScheme.background.copy(alpha = 0.45f), RoundedCornerShape(18.dp)
        ).padding(10.dp)
    ) {
        Icon(icon, contentDescription = label, tint = GuardianBlue, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall)
    }
}

// ------------------------------------------------------------------ Devices

@Composable
fun DevicesScreen(viewModel: ParentViewModel, navigate: (String) -> Unit) {
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val checklists by viewModel.deviceChecklists.collectAsStateWithLifecycle()
    val childProfiles by viewModel.childProfiles.collectAsStateWithLifecycle()
    val hiddenCount by viewModel.hiddenDeviceCount.collectAsStateWithLifecycle()
    var deviceToUnlink by remember { mutableStateOf<PairedDevice?>(null) }
    var deviceToRevoke by remember { mutableStateOf<PairedDevice?>(null) }

    val paired = devices.filter { it.paired && !it.revoked }
    val active = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()

    if (devices.isEmpty()) {
        // Clean empty state: one centered Pair button, nothing else.
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Devices, contentDescription = null, tint = GuardianBlue)
                Spacer(Modifier.width(8.dp))
                Text(
                    tr(lang, "connected_devices", "Connected Devices", "সংযুক্ত ডিভাইস"),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold
                )
            }
            StatusMessageCard(viewModel)
            Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PremiumButton(
                        text = tr(lang, "pair_new_device", "Pair New Device", "নতুন ডিভাইস পেয়ার করুন"),
                        onClick = { navigate(Routes.PAIR) },
                        modifier = Modifier.width(260.dp),
                        icon = Icons.Rounded.Link
                    )
                    if (hiddenCount > 0) {
                        SecondaryButton(
                            text = "Clean old devices ($hiddenCount)",
                            onClick = { viewModel.cleanOldDevices() },
                            modifier = Modifier.width(260.dp)
                        )
                    }
                }
            }
        }
    } else Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Devices, contentDescription = null, tint = GuardianBlue)
            Spacer(Modifier.width(8.dp))
            Text(
                tr(lang, "connected_devices", "Connected Devices", "সংযুক্ত ডিভাইস"),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold
            )
        }
        StatusMessageCard(viewModel)
        PremiumButton(
            text = tr(lang, "pair_new_device", "Pair New Device", "নতুন ডিভাইস পেয়ার করুন"),
            onClick = { navigate(Routes.PAIR) },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.Link
        )
        if (hiddenCount > 0) {
            SecondaryButton(
                text = "Clean old devices ($hiddenCount)",
                onClick = { viewModel.cleanOldDevices() },
                modifier = Modifier.fillMaxWidth()
            )
        }
        devices.forEach { device ->
                val isActive = active?.deviceId == device.deviceId && !device.revoked
                val online = isDeviceOnline(device)
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (!device.revoked) viewModel.setActiveDevice(device.deviceId)
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) {
                            GuardianBlue.copy(alpha = 0.14f)
                        } else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val childProfile = childProfiles[device.deviceId]
                            if (childProfile != null &&
                                (childProfile.first.isNotBlank() ||
                                    childProfile.second.isNotBlank())
                            ) {
                                ProfileAvatar(
                                    childProfile.first.ifBlank { device.deviceName },
                                    childProfile.second.ifBlank { null },
                                    sizeDp = 50
                                )
                            } else Box(
                                Modifier.size(50.dp).background(
                                    Brush.linearGradient(listOf(GuardianBlue, GuardianColors.Accent)),
                                    RoundedCornerShape(14.dp)
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Smartphone, contentDescription = null,
                                    tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    childProfiles[device.deviceId]?.first
                                        ?.takeIf { it.isNotBlank() }
                                        ?: device.deviceName,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    device.model.ifBlank { "Model unavailable" } +
                                        if (device.androidVersion.isNotBlank()) {
                                            " • Android ${device.androidVersion}"
                                        } else "",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                GPill(
                                    when {
                                        device.revoked -> "REVOKED"
                                        online -> "ONLINE"
                                        else -> "OFFLINE"
                                    },
                                    when {
                                        device.revoked -> GuardianColors.Danger
                                        online -> GuardianColors.Success
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                if (isActive) {
                                    Spacer(Modifier.height(6.dp))
                                    GPill("ACTIVE CHILD", GuardianBlue)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DeviceFact(
                                Icons.Rounded.Bolt, "Battery",
                                if (device.batteryPercent > 0) "${device.batteryPercent}%"
                                else "Unknown",
                                Modifier.weight(1f)
                            )
                            DeviceFact(
                                Icons.Rounded.Wifi, "Network",
                                device.networkType.ifBlank { "Unknown" },
                                Modifier.weight(1f)
                            )
                            DeviceFact(
                                Icons.Rounded.Sync, "Last sync",
                                Format.relativeTime(device.lastSyncMillis, System.currentTimeMillis()),
                                Modifier.weight(1f)
                            )
                        }
                        Text(
                            "Paired ${Format.relativeTime(device.pairedAtMillis, System.currentTimeMillis())}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        // Child setup checklist ticks (synced).
                        if (!device.revoked) {
                            val checklist = checklists[device.deviceId]
                            ChecklistTicks(
                                items = checklist?.items,
                                updatedAtMillis = checklist?.updatedAtMillis ?: 0L
                            )
                        }
                        SecondaryButton(
                            text = "View Details",
                            onClick = {
                                if (!device.revoked) viewModel.setActiveDevice(device.deviceId)
                                navigate(Routes.DEVICE_OVERVIEW)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { deviceToRevoke = device }) {
                                Text("Revoke access")
                            }
                            TextButton(onClick = { deviceToUnlink = device }) {
                                Text("Unlink device", color = GuardianColors.Danger)
                            }
                        }
                    }
                }
            }
        Spacer(Modifier.height(8.dp))
    }

    deviceToUnlink?.let { device ->
        ConfirmSheet(
            title = "Unpair device?",
            message = "Unpair ${device.deviceName}?",
            confirmText = "Unpair",
            danger = true,
            onConfirm = {
                viewModel.unlinkDevice(device)
                deviceToUnlink = null
            },
            onDismiss = { deviceToUnlink = null }
        )
    }
    deviceToRevoke?.let { device ->
        ConfirmSheet(
            title = "Revoke access?",
            message = "Revoke ${device.deviceName}?",
            confirmText = "Revoke",
            danger = true,
            onConfirm = {
                viewModel.revokeDevice(device)
                deviceToRevoke = null
            },
            onDismiss = { deviceToRevoke = null }
        )
    }
}

/** Legacy route entry points, now backed by the premium screens. */
@Composable
fun ActivityScreen(viewModel: ParentViewModel, navigate: (String) -> Unit) {
    ActivityLogScreen(
        viewModel = viewModel,
        onBack = { navigate(Routes.HOME) },
        navigate = navigate
    )
}

@Composable
fun AlertsScreen(viewModel: ParentViewModel) {
    NotificationsCenterScreen(viewModel = viewModel)
}
