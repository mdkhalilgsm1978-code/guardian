package com.guardian.parental.ui

import android.graphics.Bitmap
import android.widget.ImageView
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.SettingToggleRow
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
    val connectedDevice = devices.any { it.paired && !it.revoked }
    fun configValue(key: String, default: Boolean): Boolean =
        if (!connectedDevice) false
        else remoteConfig[key] ?: remoteToggles[key] ?: default

    ScreenScaffold(title = "Pair device", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (statusMessage != null) {
                SectionCard { Text(statusMessage!!) }
            }
            SectionCard {
                Text("Pairing code", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                PremiumButton(
                    text = if (pairingCode == null) "Generate pairing code" else "Generate new code",
                    onClick = { viewModel.generatePairingCode() },
                    modifier = Modifier.fillMaxWidth()
                )
                pairingCode?.let { code ->
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Parent email",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        viewModel.pairingEmail.ifBlank { "—" },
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
                        "Expires ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(code.expiresAtMillis))}",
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
                Text("Disconnect code", fontWeight = FontWeight.SemiBold)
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
                        "Valid until " + SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                            .format(Date(code.expiresAtMillis)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                } ?: if (disconnectExpiry > 0L) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Active until " + SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                            .format(Date(disconnectExpiry)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else Unit
            }
            SectionCard {
                Text("Child settings", fontWeight = FontWeight.SemiBold)
                if (!connectedDevice) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "No device connected",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                SettingToggleRow(
                    title = "Pause all remote features",
                    checked = configValue("remotePaused", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("remotePaused", it) }
                )
                SettingToggleRow(
                    title = "Auto-approve screenshots",
                    checked = configValue("autoScreenshot", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("autoScreenshot", it) }
                )
                SettingToggleRow(
                    title = "Auto-approve photo/video requests",
                    checked = configValue("autoPhotoVideo", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("autoPhotoVideo", it) }
                )
                SettingToggleRow(
                    title = "Gallery sharing",
                    checked = configValue("gallerySharing", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("gallerySharing", it) }
                )
                SettingToggleRow(
                    title = "Flashlight control",
                    checked = configValue("flashlightControl", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("flashlightControl", it) }
                )
                SettingToggleRow(
                    title = "Open-app control",
                    checked = configValue("openAppControl", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("openAppControl", it) }
                )
                SettingToggleRow(
                    title = "Screen-share auto-accept",
                    checked = configValue("screenShareAuto", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("screenShareAuto", it) }
                )
                SettingToggleRow(
                    title = "Call auto-answer",
                    checked = configValue("callAutoAnswer", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("callAutoAnswer", it) }
                )
                SettingToggleRow(
                    title = "Background connection",
                    checked = configValue("backgroundConnection", true),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("backgroundConnection", it) }
                )
                SettingToggleRow(
                    title = "Website filter",
                    checked = configValue("filterVpnEnabled", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("filterVpnEnabled", it) }
                )
                SettingToggleRow(
                    title = "Location sharing",
                    checked = configValue("locationSharing", false),
                    enabled = connectedDevice,
                    onCheckedChange = { viewModel.setRemoteConfigValue("locationSharing", it) }
                )
                SettingToggleRow(
                    title = "Location history",
                    checked = configValue("locationHistory", true),
                    enabled = connectedDevice,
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
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val latestLocation by viewModel.latestLocation.collectAsStateWithLifecycle()
    val paired = devices.filter { it.paired && !it.revoked }
    val enrolled = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()
    val online = isDeviceOnline(enrolled)
    var showUnlink by remember { mutableStateOf(false) }

    ScreenScaffold(title = "Device details", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusMessageCard(viewModel)
            if (enrolled == null) {
                SectionCard {
                    Text("No device connected", fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium)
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
                            Icon(Icons.Rounded.Smartphone, contentDescription = null,
                                tint = GuardianBlue, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(enrolled.deviceName, fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium)
                            Text(
                                enrolled.model.ifBlank { "Unknown" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GPill(
                            if (online) "ONLINE" else "OFFLINE",
                            if (online) GuardianColors.Success else GuardianColors.Danger
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    OverviewRow("Model", enrolled.model.ifBlank { "Unknown" })
                    OverviewRow(
                        "Android version",
                        enrolled.androidVersion.ifBlank { "Unknown" }
                    )
                    OverviewRow(
                        "Battery",
                        if (enrolled.batteryPercent > 0) "${enrolled.batteryPercent}%"
                        else "Unknown"
                    )
                    OverviewRow("Network", enrolled.networkType.ifBlank { "Unknown" })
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
                        } ?: "Unknown"
                    )
                }

                GSectionHeader("Remote")
                SectionCard {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GToolItem("Commands", Icons.Rounded.Shield, GuardianColors.Accent) { navigate(Routes.COMMANDS) }
                        GToolItem("Call", Icons.Rounded.Call, GuardianColors.Success) { navigate(Routes.CALL) }
                        GToolItem("Screen Share", Icons.Rounded.Visibility, GuardianColors.Warning) { navigate(Routes.SCREEN_SHARE) }
                        GToolItem("Gallery", Icons.Rounded.PhotoLibrary, GuardianColors.SecondaryAccent) { navigate(Routes.GALLERY) }
                        GToolItem("Messages", Icons.Rounded.Send, GuardianBlue) { navigate(Routes.MESSAGES) }
                        GToolItem("Location", Icons.Rounded.LocationOn, GuardianColors.Danger) { navigate(Routes.LOCATION) }
                        GToolItem("Internet", Icons.Rounded.Wifi, GuardianColors.Success) { navigate(Routes.INTERNET) }
                        GToolItem("Screen Time", Icons.Rounded.AccessTime, GuardianBlue) { navigate(Routes.SCREEN_TIME) }
                        GToolItem("Apps", Icons.Rounded.Apps, GuardianColors.Accent) { navigate(Routes.APPS) }
                        GToolItem("Rewards", Icons.Rounded.CardGiftcard, GuardianColors.Warning) { navigate(Routes.REWARDS) }
                        GToolItem("Filter", Icons.Rounded.FilterAlt, GuardianColors.Danger) { navigate(Routes.FILTER) }
                    }
                }
                SecondaryButton(
                    text = "Unlink ${enrolled.deviceName}",
                    onClick = { showUnlink = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showUnlink && enrolled != null) {
        com.guardian.core.designsystem.ConfirmationDialog(
            title = "Unlink device?",
            message = "Unlink ${enrolled.deviceName}?",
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
    LocationSafetyScreen(viewModel = viewModel, onBack = onBack)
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
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()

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
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusMessageCard(viewModel)
            DeviceGateCard(viewModel)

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
                                    "Unknown"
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
                                RoundedCornerShape(18.dp)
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
                                RoundedCornerShape(18.dp)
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
                    Text("No usage yet",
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
                icon = Icons.Rounded.Refresh
            )

            GSectionHeader("Schedules")
            SectionCard {
                ScheduleRow(
                    icon = Icons.Rounded.MenuBook,
                    title = "Study time",
                    ruleKey = "study_schedule",
                    rules = rules,
                    defaultRange = "16:00-18:00",
                    onToggle = { enabled, range ->
                        viewModel.setSchedule("study_schedule", enabled, range)
                    },
                    gateEnabled = connected,
                    onEdit = { editingSchedule = "study_schedule" }
                )
                ScheduleRow(
                    icon = Icons.Rounded.Bedtime,
                    title = "Bedtime",
                    ruleKey = "bedtime_schedule",
                    rules = rules,
                    defaultRange = "$bedtime-07:00",
                    onToggle = { enabled, range ->
                        viewModel.setSchedule("bedtime_schedule", enabled, range)
                    },
                    gateEnabled = connected,
                    onEdit = { editingSchedule = "bedtime_schedule" }
                )
                ScheduleRow(
                    icon = Icons.Rounded.Schedule,
                    title = "Break time",
                    ruleKey = "break_schedule",
                    rules = rules,
                    defaultRange = "12:30-13:00",
                    onToggle = { enabled, range ->
                        viewModel.setSchedule("break_schedule", enabled, range)
                    },
                    gateEnabled = connected,
                    onEdit = { editingSchedule = "break_schedule" }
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
                    shape = RoundedCornerShape(18.dp),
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
            }

            GSectionHeader("Apps today")
            if (todayUsage.isEmpty()) {
                SectionCard {
                    Text("No usage today",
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
    ruleKey: String,
    rules: List<com.guardian.core.data.SafetyRule>,
    defaultRange: String,
    gateEnabled: Boolean = true,
    onToggle: (Boolean, String) -> Unit,
    onEdit: () -> Unit
) {
    val rule = rules.rule(ruleKey)
    val enabled = gateEnabled && rule?.enabled == true
    val range = rule?.value?.takeIf { it.contains("-") } ?: defaultRange
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).background(
                GuardianBlue.copy(alpha = 0.15f), RoundedCornerShape(14.dp)
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = GuardianBlue, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clickable(enabled = gateEnabled) { onEdit() }) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(
                if (!gateEnabled) "Unknown" else if (enabled) range else "Off",
                color = if (enabled) GuardianBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        Switch(checked = enabled, onCheckedChange = { onToggle(it, range) }, enabled = gateEnabled)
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
fun AppsScreen(
    viewModel: ParentViewModel,
    onBack: () -> Unit,
    navigate: (String) -> Unit = {}
) {
    val childApps by viewModel.syncedApps.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val online by viewModel.childOnline.collectAsStateWithLifecycle()

    ScreenScaffold(title = "Apps", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusMessageCard(viewModel)
            if (!connected || !online) {
                DeviceGateCard(viewModel)
            }
            if (childApps.isEmpty() && connected) {
                SectionCard {
                    Text(
                        "No apps yet",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(
                        text = "Sync apps",
                        onClick = {
                            viewModel.sendCommand("REQUEST_SYNC", "apps")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = online
                    )
                }
            } else if (childApps.isNotEmpty()) {
                // Uniform rows: same height, icon, labels and one Open
                // button per app. Open launches the app on the child
                // phone with live screen share; parent goes to that view.
                childApps.sortedBy { it.label.lowercase() }.forEach { app ->
                    val label = app.label.ifBlank { app.packageName }
                    SectionCard {
                        Row(
                            Modifier.fillMaxWidth().height(48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(48.dp).background(
                                    GuardianBlue.copy(alpha = 0.14f),
                                    RoundedCornerShape(14.dp)
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label.trim().firstOrNull()?.uppercase() ?: "A",
                                    fontWeight = FontWeight.Bold,
                                    color = GuardianBlue,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    label,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Text(
                                    app.packageName,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            PremiumButton(
                                text = "Open",
                                onClick = {
                                    viewModel.openChildApp(app.packageName, label)
                                    navigate(Routes.SCREEN_SHARE)
                                },
                                modifier = Modifier.width(96.dp),
                                enabled = online
                            )
                        }
                    }
                }
                SecondaryButton(
                    text = "Sync apps",
                    onClick = { viewModel.sendCommand("REQUEST_SYNC", "apps") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = online
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
