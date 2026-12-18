package com.guardian.parental.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.PairedDevice
import com.guardian.core.designsystem.DeviceConnectionStatus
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

// --------------------------------------------------------------------- Home

/**
 * Home (Main design; HomeDark palette in dark theme, HomeEmpty when no
 * device is paired). Real data only: greeting/name, device selector,
 * device card, screen-time ring + week bars, quick controls, quick
 * actions, things to review, permissions & health. Extra real features
 * (flashlight/photo/video, remote-feature states, more tools) stay
 * reachable below in the same design chrome.
 */
@Composable
fun DashboardScreen(viewModel: ParentViewModel, navigate: (String) -> Unit) {
    val sn = snPalette()
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val syncedApps by viewModel.syncedApps.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val latestLocation by viewModel.latestLocation.collectAsStateWithLifecycle()
    val sessionName by viewModel.sessionName.collectAsStateWithLifecycle()
    val parentPhoto by viewModel.parentProfilePhoto.collectAsStateWithLifecycle()
    val childProfiles by viewModel.childProfiles.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val bedtime by viewModel.bedtime.collectAsStateWithLifecycle()
    val remoteToggles by viewModel.remoteToggles.collectAsStateWithLifecycle()
    val checklists by viewModel.deviceChecklists.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refreshUsage() }

    val paired = devices.filter { it.paired && !it.revoked }
    val enrolled = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()
    val online = isDeviceOnline(enrolled)
    val unread = alerts.count { !it.read }
    val todayMinutes = todayUsage.sumOf { it.foregroundMillis } / 60000
    val extraMinutes = rules.ruleValue("extra_minutes").toIntOrNull() ?: 0
    val effectiveLimit = dailyLimit + extraMinutes
    val internetPaused = rules.ruleValue("internet_pause") == "on"
    val blockedCount = parseAppBlocks(rules.ruleValue("app_block")).size
    val mostUsed = todayUsage.maxByOrNull { it.foregroundMillis }
    var cameraChoice by remember { mutableStateOf<String?>(null) }
    var showScreenTimeSheet by remember { mutableStateOf(false) }
    val report = viewModel.weeklyReport
    val parentName = sessionName?.takeIf { it.isNotBlank() } ?: "Parent"

    Column(
        Modifier.fillMaxSize().background(sn.bg)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Header: greeting + name, bell with unread badge, avatar.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (enrolled == null) "Welcome" else greetingForHour(lang),
                    color = sn.muted, fontSize = 13.sp, maxLines = 1
                )
                Text(
                    parentName, color = sn.ink, fontSize = 24.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (enrolled != null) {
                Box {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(sn.card)
                            .border(1.dp, sn.border, CircleShape)
                            .clickable { navigate(Routes.ALERTS) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Notifications,
                            contentDescription = "Notifications",
                            tint = sn.ink, modifier = Modifier.size(22.dp)
                        )
                    }
                    if (unread > 0) {
                        Box(
                            Modifier.align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
                                .heightIn(min = 18.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (sfDark(sn)) Color(0xFFEF4444)
                                    else Color(0xFFDC2626)
                                )
                                .padding(horizontal = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (unread > 99) "99+" else unread.toString(),
                                color = Color.White, fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            Box(Modifier.clickable { navigate(Routes.PROFILE) }) {
                SfAvatar(
                    parentName, parentPhoto, size = 44,
                    bg = sn.primary, fg = sn.onPrimary, fontSize = 18
                )
            }
        }

        SfStatusMessage(viewModel)
        SfUpdateBanner(viewModel, onOpenUpdate = { navigate(Routes.APP_UPDATE) })

        if (enrolled == null) {
            // HomeEmpty design.
            FirstRunWelcome(onPair = { navigate(Routes.PAIR) })
            return@Column
        }

        val childName = sfChildName(enrolled, childProfiles)

        // Device selector chips + add.
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            paired.forEach { device ->
                SnChip(
                    sfDeviceLabel(device, childProfiles),
                    device.deviceId == enrolled.deviceId
                ) { viewModel.setActiveDevice(device.deviceId) }
            }
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(sn.card)
                    .border(1.dp, sn.border, CircleShape)
                    .clickable { navigate(Routes.PAIR) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Add, contentDescription = "Add device",
                    tint = sn.primary, modifier = Modifier.size(18.dp)
                )
            }
        }

        // Device card.
        SnCard(onClick = { navigate(Routes.DEVICE_OVERVIEW) }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        sfDeviceLabel(enrolled, childProfiles), color = sn.ink,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        buildString {
                            append(
                                when {
                                    enrolled.androidVersion.isNotBlank() ->
                                        "Android ${enrolled.androidVersion}"
                                    enrolled.model.isNotBlank() -> enrolled.model
                                    else -> "Android device"
                                }
                            )
                            append(" · Last seen ${sfRelative(enrolled.lastSyncMillis)}")
                        },
                        color = sn.muted, fontSize = 13.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SfStatusPill(enrolled)
            }
            Spacer(Modifier.height(12.dp))
            SfDivider()
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Rounded.LocationOn, contentDescription = null,
                    tint = if (sfDark(sn)) Color(0xFF5EEAD4) else sn.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    latestLocation?.let {
                        "Location shared · ${sfRelative(it.recordedAtMillis)}"
                    } ?: "Location not shared yet",
                    Modifier.weight(1f), color = sn.ink, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (enrolled.batteryPercent > 0) {
                        "Battery ${enrolled.batteryPercent}%"
                    } else {
                        "Battery unknown"
                    },
                    color = sn.muted, fontSize = 14.sp, maxLines = 1
                )
            }
        }

        // Screen time today: ring, totals, week bars.
        SnCard {
            Text(
                "Screen time today", color = sn.muted, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                SfRing(
                    progress = if (effectiveLimit <= 0) 0f
                    else (todayMinutes.toFloat() / effectiveLimit).coerceIn(0f, 1f),
                    percentText = if (effectiveLimit <= 0) "—"
                    else "${(todayMinutes * 100 / effectiveLimit).coerceIn(0, 999)}%"
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (todayUsage.isEmpty() && !viewModel.hasUsageAccess) {
                            "Unknown"
                        } else {
                            Format.durationMinutes(todayMinutes)
                        },
                        color = sn.ink, fontSize = 28.sp,
                        fontWeight = FontWeight.Bold, lineHeight = 31.sp
                    )
                    Text(
                        "Limit ${Format.durationMinutes(effectiveLimit.toLong())} · " +
                            Format.durationMinutes(
                                (effectiveLimit - todayMinutes).coerceAtLeast(0)
                            ) + " left",
                        color = sn.muted, fontSize = 14.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    SnMintButton(
                        "Edit limit", { showScreenTimeSheet = true }, height = 40
                    )
                }
            }
            if (report.dailyMinutes.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                SfWeekBars(
                    values = report.dailyMinutes.map { it.second },
                    labels = report.dailyMinutes.map {
                        SimpleDateFormat("EEE", Locale.getDefault())
                            .format(Date(it.first)).take(1)
                    }
                )
            }
            if (mostUsed != null && mostUsed.foregroundMillis > 0) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Most used: ${mostUsed.appLabel.ifBlank { mostUsed.packageName }}" +
                        " · ${Format.durationMinutes(mostUsed.foregroundMillis / 60000)}",
                    color = sn.muted, fontSize = 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Quick controls (3x2 design tiles).
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SfSectionTitle(tr(lang, "dashboard_quick_controls", "Quick controls", "দ্রুত নিয়ন্ত্রণ"))
            val bedtimeRange = rules.rule("bedtime_schedule")
                ?.takeIf { it.enabled }?.value
            val bedtimeLabel = if (!bedtimeRange.isNullOrBlank() &&
                bedtimeRange.contains("-")
            ) {
                "${sfClockCompact(bedtimeRange.substringBefore("-"))} – " +
                    sfClockCompact(bedtimeRange.substringAfter("-"))
            } else {
                sfClockCompact(bedtime)
            }
            val tiles = listOf(
                SfTile(
                    tr(lang, "internet", "Internet", "ইন্টারনেট"),
                    if (internetPaused) "Paused" else "On",
                    Icons.Rounded.Wifi, "internet"
                ) { navigate(Routes.INTERNET) },
                SfTile(
                    tr(lang, "nav_screen_time", "Screen time", "স্ক্রিন টাইম"),
                    "${Format.durationMinutes(todayMinutes)} of " +
                        Format.durationMinutes(effectiveLimit.toLong()),
                    Icons.Rounded.AccessTime, "screen"
                ) { showScreenTimeSheet = true },
                SfTile(
                    tr(lang, "nav_apps", "Apps", "অ্যাপস"),
                    if (blockedCount > 0) {
                        if (blockedCount == 1) "1 blocked" else "$blockedCount blocked"
                    } else if (syncedApps.isNotEmpty()) {
                        "${syncedApps.size} apps"
                    } else {
                        "Not synced yet"
                    },
                    Icons.Rounded.Apps, "apps"
                ) { navigate(Routes.APPS) },
                SfTile(
                    tr(lang, "location", "Location", "লোকেশন"),
                    if (latestLocation != null) "Shared" else "Not shared",
                    Icons.Rounded.LocationOn, "location"
                ) { navigate(Routes.LOCATION) },
                SfTile(
                    "Bedtime", bedtimeLabel, Icons.Rounded.Bedtime, "bedtime"
                ) { navigate(Routes.SCREEN_TIME) },
                SfTile(
                    tr(lang, "nav_reports", "Reports", "রিপোর্ট"),
                    "This week ${Format.durationMinutes(report.weekTotalMinutes)}",
                    Icons.Rounded.BarChart, "reports"
                ) { navigate(Routes.REPORTS) }
            )
            tiles.chunked(3).forEach { rowTiles ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowTiles.forEach { tile ->
                        SfQuickTile(tile, Modifier.weight(1f))
                    }
                }
            }
        }

        // Quick actions (4 design buttons + extra real actions row).
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SfSectionTitle("Quick actions")
            if (!online) {
                Text(
                    "$childName's device is offline — actions need it online.",
                    color = sn.muted, fontSize = 13.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SfActionButton(
                    label = if (internetPaused) "Resume internet" else "Pause internet",
                    icon = if (internetPaused) Icons.Rounded.PlayArrow
                    else Icons.Rounded.Pause,
                    primary = true, enabled = online,
                    modifier = Modifier.weight(1f)
                ) { viewModel.setInternetPause(!internetPaused) }
                SfActionButton(
                    label = "Ring phone", icon = Icons.Rounded.Notifications,
                    primary = false, enabled = online,
                    modifier = Modifier.weight(1f)
                ) { viewModel.sendCommand("PLAY_ALERT", "alert") }
                SfActionButton(
                    label = "Message", icon = Icons.AutoMirrored.Rounded.Send,
                    primary = false, enabled = true,
                    modifier = Modifier.weight(1f)
                ) { navigate(Routes.MESSAGES) }
                SfActionButton(
                    label = "Screenshot", icon = Icons.Rounded.Screenshot,
                    primary = false, enabled = online,
                    modifier = Modifier.weight(1f)
                ) { viewModel.requestScreenshot() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SfActionButton(
                    label = "Flashlight on", icon = Icons.Rounded.FlashlightOn,
                    primary = false, enabled = online,
                    modifier = Modifier.weight(1f)
                ) { viewModel.flashlight(true) }
                SfActionButton(
                    label = "Flashlight off", icon = Icons.Rounded.FlashlightOff,
                    primary = false, enabled = online,
                    modifier = Modifier.weight(1f)
                ) { viewModel.flashlight(false) }
                SfActionButton(
                    label = "Photo", icon = Icons.Rounded.PhotoLibrary,
                    primary = false, enabled = online,
                    modifier = Modifier.weight(1f)
                ) { cameraChoice = "photo" }
                SfActionButton(
                    label = "Video", icon = Icons.Rounded.Videocam,
                    primary = false, enabled = online,
                    modifier = Modifier.weight(1f)
                ) { cameraChoice = "video" }
            }
        }

        // Things to review: unread alerts, then low battery.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SfSectionTitle("Things to review")
            val reviewAlerts = alerts.filter { !it.read }.take(2)
            val lowBattery = paired.filter {
                it.batteryPercent in 1..20
            }.take(if (reviewAlerts.isEmpty()) 2 else 1)
            if (reviewAlerts.isEmpty() && lowBattery.isEmpty()) {
                SnCard(padding = 14, onClick = { navigate(Routes.ALERTS) }) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val (bg, fg) = sfTileColors(sn, "internet")
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle, contentDescription = null,
                                tint = fg, modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "All clear", color = sn.ink, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Nothing new to review", color = sn.muted,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
            reviewAlerts.forEach { alert ->
                SnCard(padding = 14, onClick = {
                    viewModel.markAlertRead(alert.id)
                    navigate(Routes.ALERTS)
                }) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .background(alertBg(alert.type)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                alertIcon(alert.type), contentDescription = null,
                                tint = alertColor(alert.type),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                alert.title, color = sn.ink, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                alert.body.ifBlank {
                                    sfRelative(alert.createdAtMillis)
                                },
                                color = sn.muted, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        SnMintButton("Review", {
                            viewModel.markAlertRead(alert.id)
                            navigate(Routes.ALERTS)
                        }, height = 40)
                    }
                }
            }
            lowBattery.forEach { device ->
                SnCard(padding = 14, onClick = { navigate(Routes.DEVICES) }) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val (bg, fg) = sfTileColors(sn, "reports")
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Smartphone, contentDescription = null,
                                tint = fg, modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Battery low", color = sn.ink, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${sfDeviceLabel(device, childProfiles)} is at " +
                                    "${device.batteryPercent}%",
                                color = sn.muted, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        SnMintButton(
                            "Details", { navigate(Routes.DEVICES) }, height = 40
                        )
                    }
                }
            }
        }

        // Permissions & health from the child's synced checklist.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SfSectionTitle("Permissions & health")
            val checklist = checklists[enrolled.deviceId]?.items
            val healthRows = listOf(
                "Usage access" to "usageAccess",
                "Location" to "location",
                "Notifications" to "notifications",
                "Uninstall protection" to "deviceAdmin"
            )
            SnCard(padding = 0, onClick = { navigate(Routes.DEVICE_OVERVIEW) }) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    healthRows.forEachIndexed { index, (label, key) ->
                        if (index > 0) SfDivider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                label, Modifier.weight(1f), color = sn.ink,
                                fontSize = 15.sp
                            )
                            when (checklist?.get(key)) {
                                true -> SfPill("Ready", sfGreenBg(sn), sfGreenFg(sn))
                                false -> SfPill("Fix", sfAmberBg(sn), sfAmberFg(sn))
                                null -> SfPill("Unknown", sfGreyBg(sn), sfGreyFg(sn))
                            }
                        }
                    }
                }
            }
        }

        // Remote features (read-only synced states; extra real feature).
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SfSectionTitle("Remote features")
            SnCard(padding = 0) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    val rows = listOf(
                        "remotePaused" to "Remote features paused",
                        "autoScreenshot" to "Auto-approve screenshots",
                        "autoPhotoVideo" to "Auto-approve photo/video",
                        "gallerySharing" to "Gallery sharing",
                        "flashlightControl" to "Flashlight control",
                        "openAppControl" to "Open-app control",
                        "screenShareAuto" to "Auto-approve screen sharing",
                        "callAutoAnswer" to "Auto-answer calls"
                    )
                    rows.forEachIndexed { index, (key, label) ->
                        if (index > 0) SfDivider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                label, Modifier.weight(1f), color = sn.ink,
                                fontSize = 14.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val on = remoteToggles[key]
                            when {
                                on == null ->
                                    SfPill("Unknown", sfGreyBg(sn), sfGreyFg(sn))
                                on && key == "remotePaused" ->
                                    SfPill("On", sfRoseBg(sn), sfRoseFg(sn))
                                on -> SfPill("On", sfGreenBg(sn), sfGreenFg(sn))
                                else -> SfPill("Off", sfGreyBg(sn), sfGreyFg(sn))
                            }
                        }
                    }
                }
            }
        }

        // More tools (extra real features, design tiles).
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SfSectionTitle(tr(lang, "more_tools", "More tools", "আরও টুলস"))
            val tools = listOf(
                SfTile("Children", "", Icons.Rounded.People, "apps") {
                    navigate(Routes.CHILDREN)
                },
                SfTile("Activity", "", Icons.Rounded.History, "screen") {
                    navigate(Routes.ACTIVITY)
                },
                SfTile("Shared", "", Icons.Rounded.FolderShared, "internet") {
                    navigate(Routes.FOLDER)
                },
                SfTile("Messages", "", Icons.AutoMirrored.Rounded.Send, "location") {
                    navigate(Routes.MESSAGES)
                },
                SfTile("Commands", "", Icons.Rounded.Shield, "bedtime") {
                    navigate(Routes.COMMANDS)
                },
                SfTile("Gallery", "", Icons.Rounded.PhotoLibrary, "reports") {
                    navigate(Routes.GALLERY)
                },
                SfTile("Screen share", "", Icons.Rounded.Visibility, "apps") {
                    navigate(Routes.SCREEN_SHARE)
                },
                SfTile("Call", "", Icons.Rounded.Call, "internet") {
                    navigate(Routes.CALL)
                },
                SfTile("Files", "", Icons.Rounded.Folder, "screen") {
                    navigate(Routes.FILES)
                },
                SfTile("Vault", "", Icons.Rounded.Lock, "bedtime") {
                    navigate(Routes.VAULT)
                },
                SfTile("Rewards", "", Icons.Rounded.CardGiftcard, "reports") {
                    navigate(Routes.REWARDS)
                },
                SfTile("Filter", "", Icons.Rounded.FilterAlt, "location") {
                    navigate(Routes.FILTER)
                }
            )
            tools.chunked(4).forEach { rowTools ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowTools.forEach { tool ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                .background(sn.card)
                                .border(1.dp, sn.border, RoundedCornerShape(18.dp))
                                .clickable { tool.onClick() }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val (bg, fg) = sfTileColors(sn, tool.colorKey)
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(bg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    tool.icon, contentDescription = tool.label,
                                    tint = fg, modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                tool.label, color = sn.ink, fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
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
        SfCameraSheet(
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

private data class SfTile(
    val label: String,
    val value: String,
    val icon: ImageVector,
    val colorKey: String,
    val onClick: () -> Unit
)

@Composable
private fun SfQuickTile(tile: SfTile, modifier: Modifier = Modifier) {
    val sn = snPalette()
    val (bg, fg) = sfTileColors(sn, tile.colorKey)
    Column(
        modifier.heightIn(min = 100.dp)
            .clip(RoundedCornerShape(20.dp)).background(sn.card)
            .border(1.dp, sn.border, RoundedCornerShape(20.dp))
            .clickable { tile.onClick() }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(tile.icon, contentDescription = tile.label, tint = fg, modifier = Modifier.size(22.dp))
        }
        Text(
            tile.label, color = sn.ink, fontSize = 14.sp,
            fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            tile.value, color = sn.muted, fontSize = 12.sp, maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SfActionButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val sn = snPalette()
    val bg = if (primary) sn.primary else sn.mint
    val fg = if (primary) sn.onPrimary else sn.deep
    Column(
        modifier.heightIn(min = 76.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(18.dp)).background(bg)
            .clickable(enabled = enabled) { onClick() }
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
        Text(
            label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Screen-time ring: 112dp, 12dp stroke, percent centred (Main design). */
@Composable
private fun SfRing(progress: Float, percentText: String) {
    val sn = snPalette()
    val track = if (sfDark(sn)) Color(0xFF25352F) else Color(0xFFE3EEEB)
    val arc = if (sfDark(sn)) Color(0xFF2DD4BF) else sn.primary
    Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                track, -90f, 360f, false, Offset(inset, inset), arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            if (progress > 0f) {
                drawArc(
                    arc, -90f, 360f * progress.coerceIn(0f, 1f), false,
                    Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                percentText, color = sn.ink, fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text("of limit", color = sn.muted, fontSize = 12.sp)
        }
    }
}

/** Week bars: 56dp tall, radius 6, today primary, others #B9DCD7. */
@Composable
private fun SfWeekBars(values: List<Long>, labels: List<String>) {
    val sn = snPalette()
    val maxValue = (values.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
    Row(
        Modifier.fillMaxWidth().height(56.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        values.forEachIndexed { index, value ->
            val isToday = index == values.lastIndex
            val barHeight = (40f * (value.toFloat() / maxValue)).coerceIn(4f, 40f)
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom)
            ) {
                Box(
                    Modifier.fillMaxWidth().height(barHeight.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when {
                                isToday -> sn.primary
                                sfDark(sn) -> Color(0xFF2E5A53)
                                else -> Color(0xFFB9DCD7)
                            }
                        )
                )
                Text(
                    labels.getOrElse(index) { "" }, color = sn.muted,
                    fontSize = 11.sp, maxLines = 1
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Devices

/** Devices design: header + Pair, device cards, dashed add card. */
@Composable
fun DevicesScreen(viewModel: ParentViewModel, navigate: (String) -> Unit) {
    val sn = snPalette()
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val checklists by viewModel.deviceChecklists.collectAsStateWithLifecycle()
    val childProfiles by viewModel.childProfiles.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val hiddenCount by viewModel.hiddenDeviceCount.collectAsStateWithLifecycle()
    var deviceToUnlink by remember { mutableStateOf<PairedDevice?>(null) }
    var deviceToRevoke by remember { mutableStateOf<PairedDevice?>(null) }
    var deviceForOptions by remember { mutableStateOf<PairedDevice?>(null) }

    val paired = devices.filter { it.paired && !it.revoked }
    val active = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()

    SnScreen(gap = 16, bottomPadding = 16) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                tr(lang, "nav_devices", "Devices", "ডিভাইস"),
                Modifier.weight(1f), color = sn.ink, fontSize = 24.sp,
                fontWeight = FontWeight.Bold, maxLines = 1
            )
            if (devices.isNotEmpty()) {
                SnMintButton("+ Pair device", { navigate(Routes.PAIR) }, height = 44)
            }
        }
        SfStatusMessage(viewModel)
        if (devices.isEmpty()) {
            SfEmpty(
                icon = Icons.Rounded.Smartphone,
                title = "No devices yet",
                body = "Pair your child's phone or tablet to see it here.",
                modifier = Modifier.padding(vertical = 24.dp)
            )
        }
        devices.forEachIndexed { index, device ->
            val profile = childProfiles[device.deviceId]
            val name = sfChildName(device, childProfiles)
            val (avatarBg, avatarFg) = sfAvatarColors(sn, index)
            SnCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SfAvatar(
                        name, profile?.second?.ifBlank { null },
                        size = 52, bg = avatarBg, fg = avatarFg, fontSize = 20
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            name, color = sn.ink, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            device.model.ifBlank {
                                if (device.androidVersion.isNotBlank()) {
                                    "Android ${device.androidVersion}"
                                } else {
                                    "Android device"
                                }
                            },
                            color = sn.muted, fontSize = 13.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SfStatusPill(device)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SfInfoChip(
                        "Battery " + if (device.batteryPercent > 0) {
                            "${device.batteryPercent}%"
                        } else {
                            "unknown"
                        }
                    )
                    SfInfoChip(
                        "${Format.durationMinutes(dailyLimit.toLong())} limit"
                    )
                    SfInfoChip(
                        when (val seen = sfRelative(device.lastSyncMillis)) {
                            "just now" -> "Just now"
                            "never" -> "Never seen"
                            else -> seen
                        }
                    )
                    if (active?.deviceId == device.deviceId && !device.revoked) {
                        SfInfoChip("Active")
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SnPrimaryButton(
                        "Open",
                        {
                            if (!device.revoked) {
                                viewModel.setActiveDevice(device.deviceId)
                            }
                            navigate(Routes.DEVICE_OVERVIEW)
                        },
                        Modifier.weight(1f), height = 48
                    )
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                            .background(sn.card)
                            .border(1.dp, sn.border, RoundedCornerShape(16.dp))
                            .clickable { deviceForOptions = device },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.MoreHoriz,
                            contentDescription = "More options",
                            tint = sn.ink, modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        SfDashedBorder {
            SfDashedCard(onClick = { navigate(Routes.PAIR) }, padding = 20) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(sn.mint),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Add, contentDescription = null,
                        tint = sn.primary, modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (devices.isEmpty()) "Pair a child's device"
                    else "Add another child's device",
                    color = sn.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Install Safenest on their phone, then pair with a code " +
                        "or QR. Your child sees everything that is shared.",
                    color = sn.muted, fontSize = 13.sp, lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
        if (hiddenCount > 0) {
            SnMintButton(
                "Clean old devices ($hiddenCount)",
                { viewModel.cleanOldDevices() },
                Modifier.fillMaxWidth(), height = 48
            )
        }
    }

    deviceForOptions?.let { device ->
        val checklist = checklists[device.deviceId]
        SfSheet(
            icon = Icons.Rounded.Smartphone, iconBg = sn.mint, iconFg = sn.deep,
            title = sfChildName(device, childProfiles),
            body = listOf(
                device.model.ifBlank { "Android device" },
                if (device.networkType.isNotBlank()) device.networkType else null,
                "Paired ${sfRelative(device.pairedAtMillis)}",
                "Last sync ${sfRelative(device.lastSyncMillis)}"
            ).filterNotNull().joinToString(" · "),
            onDismiss = { deviceForOptions = null }
        ) {
            if (!device.revoked && checklist?.items != null) {
                val items = checklist.items
                val done = items.values.count { it }
                Text(
                    "Setup checklist: $done of ${items.size} done",
                    color = sn.muted, fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(4.dp))
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SnPrimaryButton("Open device", {
                    if (!device.revoked) viewModel.setActiveDevice(device.deviceId)
                    deviceForOptions = null
                    navigate(Routes.DEVICE_OVERVIEW)
                }, Modifier.fillMaxWidth())
                if (!device.revoked &&
                    active?.deviceId != device.deviceId
                ) {
                    SnMintButton("Make active", {
                        viewModel.setActiveDevice(device.deviceId)
                        deviceForOptions = null
                    }, Modifier.fillMaxWidth())
                }
                SnMintButton("Sync now", {
                    viewModel.syncNow()
                    deviceForOptions = null
                }, Modifier.fillMaxWidth())
                if (!device.revoked) {
                    SnMintButton("Revoke access", {
                        deviceForOptions = null
                        deviceToRevoke = device
                    }, Modifier.fillMaxWidth(), soft = true)
                }
                SnMintButton("Unpair device", {
                    deviceForOptions = null
                    deviceToUnlink = device
                }, Modifier.fillMaxWidth(), soft = true)
                SnMintButton(
                    "Cancel", { deviceForOptions = null },
                    Modifier.fillMaxWidth(), soft = true
                )
            }
        }
    }

    deviceToUnlink?.let { device ->
        // SheetUnpair design.
        ConfirmSheet(
            title = "Unpair ${sfDeviceLabel(device, childProfiles)}?",
            message = "Screen time limits, app rules and location sharing " +
                "will stop. You can pair this phone again later with a new code.",
            confirmText = "Yes, unpair",
            danger = true,
            onConfirm = {
                viewModel.unlinkDevice(device)
                deviceToUnlink = null
            },
            onDismiss = { deviceToUnlink = null },
            cancelText = "Keep paired",
            icon = Icons.Rounded.Link,
            infoLabel = "${sfChildName(device, childProfiles)} · " +
                device.model.ifBlank { "Android device" },
            infoValue = when {
                device.revoked -> "Revoked"
                isDeviceOnline(device) -> "Online"
                else -> "Offline"
            }
        )
    }
    deviceToRevoke?.let { device ->
        ConfirmSheet(
            title = "Revoke access?",
            message = "${sfDeviceLabel(device, childProfiles)} will lose access " +
                "to this family. You can pair it again later with a new code.",
            confirmText = "Revoke access",
            danger = true,
            onConfirm = {
                viewModel.revokeDevice(device)
                deviceToRevoke = null
            },
            onDismiss = { deviceToRevoke = null },
            icon = Icons.Rounded.Lock,
            infoLabel = "${sfChildName(device, childProfiles)} · " +
                device.model.ifBlank { "Android device" },
            infoValue = if (isDeviceOnline(device)) "Online" else "Offline"
        )
    }
}

/** Legacy route entry points, now backed by the design screens. */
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
