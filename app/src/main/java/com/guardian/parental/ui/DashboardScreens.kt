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
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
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
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.designsystem.DeviceConnectionStatus
import com.guardian.core.designsystem.EmptyState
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
    val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val weekUsage by viewModel.weekUsage.collectAsStateWithLifecycle()
    val syncedApps by viewModel.syncedApps.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val latestLocation by viewModel.latestLocation.collectAsStateWithLifecycle()
    val lastSync by viewModel.lastSyncMillis.collectAsStateWithLifecycle()
    val pending by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val sessionName by viewModel.sessionName.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val remoteToggles by viewModel.remoteToggles.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshDevice()
        viewModel.refreshUsage()
    }

    val paired = devices.filter { it.paired && !it.revoked }
    val enrolled = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()
    val online = isDeviceOnline(enrolled)
    val unread = alerts.count { !it.read }
    val todayMinutes = todayUsage.sumOf { it.foregroundMillis } / 60000
    val extraMinutes = rules.ruleValue("extra_minutes").toIntOrNull() ?: 0
    val effectiveLimit = dailyLimit + extraMinutes
    val internetPaused = rules.ruleValue("internet_pause") == "on"
    val mostUsed = todayUsage.maxByOrNull { it.foregroundMillis }
    val report = viewModel.weeklyReport
    val dayLabels = report.dailyMinutes.map {
        SimpleDateFormat("EEE", Locale.getDefault()).format(Date(it.first))
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header: logo, greeting, bell with unread badge, avatar, settings.
        Row(verticalAlignment = Alignment.CenterVertically) {
            GuardianLogo(sizeDp = 44)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    greetingForHour(lang) +
                        if (!sessionName.isNullOrBlank()) ", $sessionName" else "",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    tr(lang, "dashboard_subtitle", "Guardian Parent dashboard", "গার্ডিয়ান প্যারেন্ট ড্যাশবোর্ড"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            IconButton(onClick = { navigate(Routes.NOTIFICATIONS) }) {
                BadgedBox(badge = {
                    if (unread > 0) {
                        Badge(containerColor = GuardianBlue, contentColor = Color.White) {
                            Text(unread.toString())
                        }
                    }
                }) {
                    Icon(Icons.Outlined.Notifications, contentDescription = "Notifications")
                }
            }
            Box(Modifier.clickable { navigate(Routes.PROFILE) }) {
                GAvatar(sessionName, sizeDp = 40)
            }
            IconButton(onClick = { navigate(Routes.PROFILE) }) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
            }
        }

        StatusMessageCard(viewModel)

        // In-app update banner (only when a newer release exists).
        UpdateBanner(viewModel)

        // Connected child device.
        GSectionHeader(
            tr(lang, "connected_child_device", "Connected Child Device", "সংযুক্ত শিশুর ডিভাইস"),
            tr(lang, "nav_devices", "Devices", "ডিভাইস")
        ) { navigate(Routes.DEVICES) }
        if (enrolled == null) {
            SectionCard {
                Text("No child device paired yet", fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pair a child device with a temporary code or QR. Pairing needs " +
                        "approval on both devices.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                PremiumButton(
                    text = "Pair a device",
                    onClick = { navigate(Routes.PAIR) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.Link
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
                        Box(
                            Modifier.size(54.dp).background(
                                Brush.linearGradient(listOf(GuardianBlue, GuardianColors.Accent)),
                                RoundedCornerShape(16.dp)
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Smartphone, contentDescription = null,
                                tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(enrolled.deviceName, fontWeight = FontWeight.Bold,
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
                            Icons.Outlined.Bolt, "Battery",
                            if (enrolled.batteryPercent > 0) "${enrolled.batteryPercent}%"
                            else "Unavailable",
                            Modifier.weight(1f)
                        )
                        DeviceFact(
                            Icons.Outlined.Wifi, "Network",
                            enrolled.networkType.ifBlank { "Unavailable" },
                            Modifier.weight(1f)
                        )
                        DeviceFact(
                            Icons.Outlined.Sync, "Last sync",
                            Format.relativeTime(
                                maxOf(enrolled.lastSyncMillis, lastSync),
                                System.currentTimeMillis()
                            ),
                            Modifier.weight(1f)
                        )
                    }
                    if (pending > 0) {
                        Text(
                            "$pending event(s) waiting to sync",
                            color = GuardianColors.Warning,
                            style = MaterialTheme.typography.bodySmall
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
                    subtitle = if (internetPaused) "Paused on child device" else "On • tap to pause",
                    icon = if (internetPaused) Icons.Outlined.WifiOff else Icons.Outlined.Wifi,
                    color = if (internetPaused) GuardianColors.Warning else GuardianColors.Success,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.INTERNET) }
                GQuickCard(
                    title = tr(lang, "nav_screen_time", "Screen Time", "স্ক্রিন টাইম"),
                    subtitle = "${Format.durationMinutes(todayMinutes)} of " +
                        Format.durationMinutes(effectiveLimit.toLong()) + " today",
                    icon = Icons.Outlined.AccessTime,
                    color = GuardianBlue,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.SCREEN_TIME) }
                GQuickCard(
                    title = tr(lang, "nav_apps", "Apps", "অ্যাপস"),
                    subtitle = if (syncedApps.isEmpty()) "No apps synced yet"
                    else "${syncedApps.size} apps on child device",
                    icon = Icons.Outlined.Apps,
                    color = GuardianColors.Accent,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.APPS) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GQuickCard(
                    title = tr(lang, "device", "Device", "ডিভাইস"),
                    subtitle = enrolled?.let {
                        if (online) "Online • ${it.batteryPercent}% battery" else "Offline"
                    } ?: "No device paired",
                    icon = Icons.Outlined.Devices,
                    color = GuardianColors.SecondaryAccent,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.DEVICES) }
                GQuickCard(
                    title = tr(lang, "safety", "Safety", "নিরাপত্তা"),
                    subtitle = latestLocation?.let {
                        "Location ${Format.relativeTime(it.recordedAtMillis, System.currentTimeMillis())}"
                    } ?: "Location unavailable",
                    icon = Icons.Outlined.LocationOn,
                    color = GuardianColors.Danger,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.LOCATION) }
                GQuickCard(
                    title = tr(lang, "nav_reports", "Reports", "রিপোর্ট"),
                    subtitle = "Week: ${Format.durationMinutes(report.weekTotalMinutes)}",
                    icon = Icons.Outlined.BarChart,
                    color = GuardianColors.Warning,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.REPORTS) }
            }
        }

        // Activity overview.
        GSectionHeader(
            tr(lang, "activity_overview", "Activity Overview", "কার্যকলাপের সারসংক্ষেপ"),
            tr(lang, "nav_reports", "Reports", "রিপোর্ট")
        ) { navigate(Routes.REPORTS) }
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Screen time today", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (todayUsage.isEmpty() && !viewModel.hasUsageAccess) "Unavailable"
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
                    if (syncedApps.isEmpty()) {
                        "No app usage yet. It appears here once the child device syncs " +
                            "usage or usage access is granted on this phone."
                    } else {
                        "${syncedApps.size} apps synced from the child device; no usage " +
                            "time recorded today yet."
                    },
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
            tr(lang, "recent_alerts", "Recent Alerts", "সাম্প্রতিক সতর্কতা"),
            tr(lang, "nav_notifications", "Notifications", "নোটিফিকেশন")
        ) { navigate(Routes.NOTIFICATIONS) }
        if (alerts.isEmpty()) {
            SectionCard {
                Text("No alerts yet. Safety alerts will appear here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            alerts.take(3).forEach { alert ->
                SectionCard(onClick = { navigate(Routes.NOTIFICATIONS) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(42.dp).background(
                                alertColor(alert.type).copy(alpha = 0.15f), RoundedCornerShape(12.dp)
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
                GToolItem("Messages", Icons.Outlined.Send, GuardianBlue) { navigate(Routes.MESSAGES) }
                GToolItem("Commands", Icons.Outlined.Shield, GuardianColors.Accent) { navigate(Routes.COMMANDS) }
                GToolItem("Gallery", Icons.Outlined.PhotoLibrary, GuardianColors.SecondaryAccent) { navigate(Routes.GALLERY) }
                GToolItem("Screen Share", Icons.Outlined.Visibility, GuardianColors.Warning) { navigate(Routes.SCREEN_SHARE) }
                GToolItem("Call", Icons.Outlined.Call, GuardianColors.Success) { navigate(Routes.CALL) }
                GToolItem("Files", Icons.Outlined.Folder, GuardianBlue) { navigate(Routes.FILES) }
                GToolItem("Vault", Icons.Outlined.Lock, GuardianColors.Accent) { navigate(Routes.VAULT) }
                GToolItem("Rewards", Icons.Outlined.CardGiftcard, GuardianColors.Warning) { navigate(Routes.REWARDS) }
                GToolItem("Filter", Icons.Outlined.FilterAlt, GuardianColors.Danger) { navigate(Routes.FILTER) }
                GToolItem("Pair", Icons.Outlined.Link, GuardianColors.SecondaryAccent) { navigate(Routes.PAIR) }
            }
        }

        // Visible quick actions (v1.2.0 functionality, kept reachable).
        GSectionHeader("Quick actions on child device")
        SectionCard {
            Text(
                "Every action is visible on the child device. Flashlight, alert sound, " +
                    "message, location, status and gallery work in the background with " +
                    "the screen off. Calls, screenshot, photo, video and screen share " +
                    "wake the phone so Android can show its permission/camera screen " +
                    "(unlock may be needed). Results appear in Remote commands history.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton("Flashlight on", { viewModel.flashlight(true) }, Modifier.weight(1f))
                SecondaryButton("Flashlight off", { viewModel.flashlight(false) }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton("Screenshot", { viewModel.requestScreenshot() }, Modifier.weight(1f))
                SecondaryButton("Photo", { viewModel.requestPhoto() }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton("Video", { viewModel.requestVideo() }, Modifier.weight(1f))
                SecondaryButton("Gallery", { navigate(Routes.GALLERY) }, Modifier.weight(1f))
            }
        }

        // Child consent toggles (read-only here; set on the child device).
        GSectionHeader("Child remote features")
        SectionCard {
            Text(
                "Standing consent toggles set on the child device. Only the child " +
                    "device can change them; when auto-approve is off, each request " +
                    "must be approved on the child's phone.",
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

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GQuickCard(
                title = "This phone",
                subtitle = "Battery ${info?.batteryPercent ?: 0}% • ${info?.networkType ?: "Unknown"}",
                icon = Icons.Outlined.Bolt,
                color = GuardianColors.Warning,
                modifier = Modifier.weight(1f)
            ) { navigate(Routes.DEVICE_OVERVIEW) }
            GQuickCard(
                title = "Connection",
                subtitle = if (pending > 0) "$pending queued • tap to sync"
                else "Synced ${Format.relativeTime(lastSync, System.currentTimeMillis())}",
                icon = Icons.Outlined.Refresh,
                color = GuardianColors.SecondaryAccent,
                modifier = Modifier.weight(1f)
            ) { navigate(Routes.CONNECTION) }
        }
        Text(
            viewModel.firebaseStatus,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(8.dp))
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
            MaterialTheme.colorScheme.background.copy(alpha = 0.45f), RoundedCornerShape(14.dp)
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
    val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
    val pending by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val lastSync by viewModel.lastSyncMillis.collectAsStateWithLifecycle()
    val checklists by viewModel.deviceChecklists.collectAsStateWithLifecycle()
    val hiddenCount by viewModel.hiddenDeviceCount.collectAsStateWithLifecycle()
    var deviceToUnlink by remember { mutableStateOf<PairedDevice?>(null) }
    var deviceToRevoke by remember { mutableStateOf<PairedDevice?>(null) }

    val paired = devices.filter { it.paired && !it.revoked }
    val active = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Devices, contentDescription = null, tint = GuardianBlue)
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
            icon = Icons.Outlined.Link
        )
        if (hiddenCount > 0) {
            SecondaryButton(
                text = "Clean old devices ($hiddenCount)",
                onClick = { viewModel.cleanOldDevices() },
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (devices.isEmpty()) {
            EmptyState(
                "No devices yet",
                "Pair a child device to see it here. Pairing requires approval on both " +
                    "devices and codes expire in 10 minutes."
            )
        } else {
            if (paired.size > 1) {
                Text(
                    "Tap a device to make it the active child. Commands and controls " +
                        "apply to the active device.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            devices.forEach { device ->
                val isActive = active?.deviceId == device.deviceId && !device.revoked
                val online = isDeviceOnline(device)
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (!device.revoked) viewModel.setActiveDevice(device.deviceId)
                    },
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) {
                            GuardianBlue.copy(alpha = 0.14f)
                        } else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(50.dp).background(
                                    Brush.linearGradient(listOf(GuardianBlue, GuardianColors.Accent)),
                                    RoundedCornerShape(15.dp)
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Smartphone, contentDescription = null,
                                    tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(device.deviceName, fontWeight = FontWeight.Bold,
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
                                Icons.Outlined.Bolt, "Battery",
                                if (device.batteryPercent > 0) "${device.batteryPercent}%"
                                else "Unavailable",
                                Modifier.weight(1f)
                            )
                            DeviceFact(
                                Icons.Outlined.Wifi, "Network",
                                device.networkType.ifBlank { "Unavailable" },
                                Modifier.weight(1f)
                            )
                            DeviceFact(
                                Icons.Outlined.Sync, "Last sync",
                                Format.relativeTime(device.lastSyncMillis, System.currentTimeMillis()),
                                Modifier.weight(1f)
                            )
                        }
                        Text(
                            "Paired ${Format.relativeTime(device.pairedAtMillis, System.currentTimeMillis())}" +
                                if (pending > 0 && isActive) " • $pending event(s) queued" else "",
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SecondaryButton(
                                text = "View Details",
                                onClick = {
                                    if (!device.revoked) viewModel.setActiveDevice(device.deviceId)
                                    navigate(Routes.DEVICE_OVERVIEW)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SecondaryButton(
                                text = "Remote",
                                onClick = {
                                    if (!device.revoked) viewModel.setActiveDevice(device.deviceId)
                                    navigate(Routes.COMMANDS)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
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
        }

        if (active != null) {
            GSectionHeader("Remote entry • ${active.deviceName}")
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
                    GToolItem("Rewards", Icons.Outlined.CardGiftcard, GuardianColors.Warning) { navigate(Routes.REWARDS) }
                }
            }
        }

        SectionCard {
            Text("This phone", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                info?.let {
                    "${it.manufacturer} ${it.model} • Android ${it.androidVersion} • " +
                        "Battery ${it.batteryPercent}% • ${it.networkType}"
                } ?: "Device information unavailable",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Last sync ${Format.relativeTime(lastSync, System.currentTimeMillis())}" +
                    if (pending > 0) " • $pending event(s) queued" else " • nothing queued",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Connection & sync",
                onClick = { navigate(Routes.CONNECTION) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(8.dp))
    }

    deviceToUnlink?.let { device ->
        ConfirmationDialog(
            title = "Unlink device?",
            message = "${device.deviceName} will be removed from Guardian Parent. " +
                "You can pair it again later with a new code.",
            confirmText = "Unlink",
            onConfirm = {
                viewModel.unlinkDevice(device)
                deviceToUnlink = null
            },
            onDismiss = { deviceToUnlink = null }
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

/** Legacy route entry points, now backed by the premium screens. */
@Composable
fun ActivityScreen(viewModel: ParentViewModel, navigate: (String) -> Unit) {
    ReportsScreen(viewModel = viewModel, navigate = navigate)
}

@Composable
fun AlertsScreen(viewModel: ParentViewModel) {
    NotificationsCenterScreen(viewModel = viewModel)
}
