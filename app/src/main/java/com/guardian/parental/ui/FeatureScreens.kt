package com.guardian.parental.ui

import android.content.Intent
import android.graphics.Bitmap
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.SafetyRule
import com.guardian.core.logic.Format
import com.guardian.parental.viewmodel.ParentViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

// ------------------------------------------------------------------ Pairing
// Design dc_25: header, instruction line, QR card (176dp QR, divider,
// 6 digit boxes, expiry countdown), Share/New code, transparency card.
// Disconnect code + child settings (existing real features) sit below.

@Composable
fun PairDeviceScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val sn = snPalette()
    val context = LocalContext.current
    val pairingCode by viewModel.pairingCode.collectAsStateWithLifecycle()
    val disconnectCode by viewModel.disconnectCode.collectAsStateWithLifecycle()
    val disconnectExpiry by viewModel.disconnectCodeExpiry.collectAsStateWithLifecycle()
    val remoteConfig by viewModel.remoteConfig.collectAsStateWithLifecycle()
    val remoteToggles by viewModel.remoteToggles.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Design shows a code straight away: generate one on entry if needed.
    LaunchedEffect(Unit) {
        if (viewModel.pairingCode.value == null) viewModel.generatePairingCode()
    }
    LaunchedEffect(pairingCode) {
        qrBitmap = pairingCode?.let {
            try {
                viewModel.pairingManager.qrBitmap(it.qrPayload())
            } catch (e: Exception) {
                null
            }
        }
    }
    LaunchedEffect(pairingCode?.expiresAtMillis) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000)
        }
    }

    val connectedDevice = devices.any { it.paired && !it.revoked }
    fun configValue(key: String, default: Boolean): Boolean =
        if (!connectedDevice) false
        else remoteConfig[key] ?: remoteToggles[key] ?: default

    val code = pairingCode
    val remainingSec = if (code == null) 0L
        else ((code.expiresAtMillis - nowMillis) / 1000).coerceAtLeast(0)

    SnScreen(gap = 16) {
        SnHeader("Pair a device", onBack = onBack, titleSize = 24)
        Text(
            "On your child's phone, open Safenest Child and choose " +
                "\"Pair with parent\". Then scan this QR or type the code.",
            color = sn.muted, fontSize = 15.sp, lineHeight = 22.sp
        )
        StatusMessageCard(viewModel)

        SnCard(radius = 28, padding = 20) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val bitmap = qrBitmap
                if (bitmap != null && remainingSec > 0) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Pairing QR code",
                        modifier = Modifier.size(176.dp).clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        Modifier.size(176.dp).clip(RoundedCornerShape(12.dp))
                            .background(sn.soft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (code == null) "Generating…" else "Code expired",
                            color = sn.muted, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.weight(1f).height(1.dp).background(sn.divider))
                    Text("or enter code", color = sn.muted, fontSize = 13.sp)
                    Box(Modifier.weight(1f).height(1.dp).background(sn.divider))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val digits = code?.code?.padStart(6, '0')?.take(6) ?: "------"
                    digits.forEach { digit ->
                        Box(
                            Modifier.size(width = 44.dp, height = 56.dp)
                                .clip(RoundedCornerShape(14.dp)).background(sn.bg)
                                .border(1.dp, sn.border, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(digit.toString(), color = sn.ink, fontSize = 24.sp,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.AccessTime, contentDescription = null,
                        tint = sn.muted, modifier = Modifier.size(16.dp))
                    Text(
                        when {
                            code == null -> "Generating code…"
                            remainingSec <= 0 -> "Code expired — tap New code"
                            else -> String.format(
                                Locale.US, "Code expires in %02d:%02d",
                                remainingSec / 60, remainingSec % 60
                            )
                        },
                        color = sn.muted, fontSize = 13.sp
                    )
                }
                if (viewModel.pairingEmail.isNotBlank()) {
                    Text(
                        "Parent email: ${viewModel.pairingEmail}",
                        color = sn.muted, fontSize = 13.sp, textAlign = TextAlign.Center
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SnPrimaryButton(
                text = "Share code",
                onClick = {
                    val text = "Safenest pairing code: ${code?.code ?: ""}" +
                        if (viewModel.pairingEmail.isNotBlank())
                            "\nParent email: ${viewModel.pairingEmail}" else ""
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    try {
                        context.startActivity(Intent.createChooser(intent, "Share code"))
                    } catch (e: Exception) {
                        // No share target; code stays visible above.
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = code != null && remainingSec > 0
            )
            SnMintButton(
                text = "New code",
                onClick = { viewModel.generatePairingCode() },
                modifier = Modifier.weight(1f)
            )
        }

        SnCard {
            Text("What your child will be told", color = sn.ink, fontSize = 15.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Which rules you set, that you can see screen time and " +
                    "location, and that they can see the activity log.",
                color = sn.muted, fontSize = 13.sp, lineHeight = 19.sp
            )
        }

        val connected = devices.filter { it.paired && !it.revoked }
        if (connected.isNotEmpty()) {
            SnCard(radius = 20) {
                Text("Connected devices", color = sn.ink, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold)
                connected.forEach { device ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        device.deviceName +
                            if (device.model.isNotBlank()) " (${device.model})" else "",
                        color = sn.muted, fontSize = 14.sp
                    )
                }
            }
        }

        SnCard(radius = 20) {
            Text("Disconnect code", color = sn.ink, fontSize = 15.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Needed on the child phone to disconnect or change locked settings.",
                color = sn.muted, fontSize = 13.sp, lineHeight = 19.sp
            )
            Spacer(Modifier.height(12.dp))
            SnMintButton(
                text = if (disconnectExpiry > 0L) "Generate new disconnect code"
                    else "Generate disconnect code",
                onClick = { viewModel.generateDisconnectCode() },
                modifier = Modifier.fillMaxWidth()
            )
            disconnectCode?.let { dc ->
                Spacer(Modifier.height(12.dp))
                Text(dc.code.chunked(3).joinToString(" "), color = sn.deep,
                    fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Valid until " + SimpleDateFormat("d MMM yyyy", Locale.getDefault())
                        .format(Date(dc.expiresAtMillis)),
                    color = sn.muted, fontSize = 13.sp
                )
            } ?: if (disconnectExpiry > 0L) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Active until " + SimpleDateFormat("d MMM yyyy", Locale.getDefault())
                        .format(Date(disconnectExpiry)),
                    color = sn.muted, fontSize = 13.sp
                )
            } else Unit
        }

        SnCard(radius = 20, padding = 0) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                Text("Child settings", color = sn.ink, fontSize = 15.sp,
                    fontWeight = FontWeight.Bold)
                if (!connectedDevice) {
                    Text("No device connected", color = sn.muted, fontSize = 13.sp)
                }
            }
            val toggles = listOf(
                "remotePaused" to "Pause all remote features",
                "autoScreenshot" to "Auto-approve screenshots",
                "autoPhotoVideo" to "Auto-approve photo/video requests",
                "gallerySharing" to "Gallery sharing",
                "flashlightControl" to "Flashlight control",
                "openAppControl" to "Open-app control",
                "screenShareAuto" to "Screen-share auto-accept",
                "callAutoAnswer" to "Call auto-answer",
                "backgroundConnection" to "Background connection",
                "filterVpnEnabled" to "Website filter",
                "locationSharing" to "Location sharing",
                "locationHistory" to "Location history"
            )
            toggles.forEachIndexed { index, (key, title) ->
                if (index > 0) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        .height(1.dp).background(sn.divider))
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, color = sn.ink, fontSize = 15.sp,
                        modifier = Modifier.weight(1f))
                    SnSwitch(
                        checked = configValue(key, key == "backgroundConnection" || key == "locationHistory"),
                        enabled = connectedDevice,
                        onCheckedChange = { viewModel.setRemoteConfigValue(key, it) }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------- Device overview

@Composable
fun DeviceOverviewScreen(
    viewModel: ParentViewModel,
    onBack: () -> Unit,
    navigate: (String) -> Unit = {}
) {
    val sn = snPalette()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val latestLocation by viewModel.latestLocation.collectAsStateWithLifecycle()
    val dev = rememberSnDevice(viewModel)
    val enrolled = dev.device
    val online = isDeviceOnline(enrolled)
    var showUnlink by remember { mutableStateOf(false) }

    SnScreen {
        SnHeader("Device", onBack = onBack, eyebrow = dev.label) {
            if (enrolled != null) SnOnlinePill(online, connected = true)
        }
        StatusMessageCard(viewModel)
        if (enrolled == null) {
            SnEmptyCard("No device connected", "Pair a device to see it here.")
            SnPrimaryButton(
                text = "Pair a device",
                onClick = { navigate(Routes.PAIR) },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            SnDeviceTabs(selected = "Overview", navigate = navigate)
            SnCard(radius = 28, padding = 20) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(54.dp).clip(RoundedCornerShape(16.dp))
                            .background(sn.mint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Smartphone, contentDescription = null,
                            tint = sn.deep, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(enrolled.deviceName, color = sn.ink, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Text(enrolled.model.ifBlank { "Unknown" },
                            color = sn.muted, fontSize = 13.sp)
                    }
                    SnOnlinePill(online, connected = true)
                }
                Spacer(Modifier.height(12.dp))
                OverviewRow("Model", enrolled.model.ifBlank { "Unknown" })
                OverviewRow("Android version", enrolled.androidVersion.ifBlank { "Unknown" })
                OverviewRow("Battery",
                    if (enrolled.batteryPercent > 0) "${enrolled.batteryPercent}%" else "Unknown")
                OverviewRow("Network", enrolled.networkType.ifBlank { "Unknown" })
                OverviewRow("Internet",
                    if (rules.ruleValue("internet_pause") == "on") "Paused by parent" else "On")
                OverviewRow("Last sync",
                    Format.relativeTime(enrolled.lastSyncMillis, System.currentTimeMillis()))
                OverviewRow("Paired",
                    Format.relativeTime(enrolled.pairedAtMillis, System.currentTimeMillis()))
                OverviewRow("Location", latestLocation?.let {
                    String.format(Locale.US, "%.5f, %.5f", it.latitude, it.longitude) +
                        " · ${Format.relativeTime(it.recordedAtMillis, System.currentTimeMillis())}"
                } ?: "Unknown")
            }

            GSectionHeader("Remote")
            SnCard(radius = 20) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GToolItem("Commands", Icons.Rounded.Shield, Color(0xFFF59E0B)) { navigate(Routes.COMMANDS) }
                    GToolItem("Call", Icons.Rounded.Call, Color(0xFF16A34A)) { navigate(Routes.CALL) }
                    GToolItem("Screen Share", Icons.Rounded.Visibility, Color(0xFF8A5200)) { navigate(Routes.SCREEN_SHARE) }
                    GToolItem("Gallery", Icons.Rounded.PhotoLibrary, sn.primary) { navigate(Routes.GALLERY) }
                    GToolItem("Messages", Icons.Rounded.Send, sn.primary) { navigate(Routes.MESSAGES) }
                    GToolItem("Location", Icons.Rounded.LocationOn, Color(0xFFB4233A)) { navigate(Routes.LOCATION) }
                    GToolItem("Internet", Icons.Rounded.Wifi, Color(0xFF16A34A)) { navigate(Routes.INTERNET) }
                    GToolItem("Screen Time", Icons.Rounded.AccessTime, sn.primary) { navigate(Routes.SCREEN_TIME) }
                    GToolItem("Apps", Icons.Rounded.Apps, Color(0xFFF59E0B)) { navigate(Routes.APPS) }
                    GToolItem("Rewards", Icons.Rounded.CardGiftcard, Color(0xFF8A5200)) { navigate(Routes.REWARDS) }
                    GToolItem("Filter", Icons.Rounded.FilterAlt, Color(0xFFB4233A)) { navigate(Routes.FILTER) }
                }
            }
            SnMintButton(
                text = "Unlink ${enrolled.deviceName}",
                onClick = { showUnlink = true },
                modifier = Modifier.fillMaxWidth(), soft = true
            )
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
    val sn = snPalette()
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1f), color = sn.muted, fontSize = 14.sp)
        Text(value, color = sn.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** AppRules design tab row, shared by device screens. */
@Composable
internal fun SnDeviceTabs(selected: String, navigate: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SnChip("Overview", selected == "Overview") {
            if (selected != "Overview") navigate(Routes.DEVICE_OVERVIEW)
        }
        SnChip("Apps", selected == "Apps") {
            if (selected != "Apps") navigate(Routes.APPS)
        }
        SnChip("Time", selected == "Time") {
            if (selected != "Time") navigate(Routes.SCREEN_TIME)
        }
        SnChip("Location", selected == "Location") {
            if (selected != "Location") navigate(Routes.LOCATION)
        }
    }
}

@Composable
fun LocationScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    LocationSafetyScreen(viewModel = viewModel, onBack = onBack)
}

// -------------------------------------------------------------- Screen time

@Composable
fun ScreenTimeScreen(
    viewModel: ParentViewModel,
    onBack: () -> Unit,
    navigate: (String) -> Unit = {}
) {
    val sn = snPalette()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val weekUsage by viewModel.weekUsage.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val bedtime by viewModel.bedtime.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val dev = rememberSnDevice(viewModel)
    var editingSchedule by remember { mutableStateOf<String?>(null) }
    var showLimitSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refreshUsage() }

    val todayMinutes = todayUsage.sumOf { it.foregroundMillis } / 60000
    val extraMinutes = rules.ruleValue("extra_minutes").toIntOrNull() ?: 0
    val effectiveLimit = dailyLimit + extraMinutes
    val remaining = (effectiveLimit - todayMinutes).coerceAtLeast(0)
    val byDay = weekUsage.groupBy { it.dayStartMillis }
        .mapValues { (_, entries) -> entries.sumOf { it.foregroundMillis } / 60000 }
        .toSortedMap()
    val maxAppMinutes = todayUsage.maxOfOrNull { it.foregroundMillis / 60000 } ?: 0L

    SnScreen {
        SnHeader("Screen time", onBack = onBack, eyebrow = dev.label)
        StatusMessageCard(viewModel)
        if (!connected) SnEmptyCard("No device connected", "Pair a device to set limits.")
        SnDeviceTabs(selected = "Time", navigate = navigate)

        SnCard(radius = 28, padding = 20) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                GProgressRing(
                    progress = if (effectiveLimit <= 0) 0f
                        else (todayMinutes.toFloat() / effectiveLimit).coerceIn(0f, 1f),
                    modifier = Modifier.size(180.dp),
                    color = if (todayMinutes >= effectiveLimit && effectiveLimit > 0)
                        Color(0xFFE11D48) else sn.primary
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (todayUsage.isEmpty() && !viewModel.hasUsageAccess) "Unknown"
                            else snDurationHm(todayMinutes),
                            color = sn.ink, fontSize = 28.sp, fontWeight = FontWeight.Bold
                        )
                        Text("used today", color = sn.muted, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                            .background(sn.bg).padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(snDurationHm(remaining), color = sn.ink, fontSize = 20.sp,
                            fontWeight = FontWeight.Bold)
                        Text("remaining", color = sn.muted, fontSize = 13.sp)
                    }
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                            .background(sn.bg).clickable { showLimitSheet = true }
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(snDurationHm(effectiveLimit.toLong()), color = sn.ink,
                            fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (extraMinutes > 0) "limit incl. +$extraMinutes bonus"
                            else "daily limit · tap to change",
                            color = sn.muted, fontSize = 13.sp, textAlign = TextAlign.Center
                        )
                    }
                }
                if (todayMinutes >= effectiveLimit && effectiveLimit > 0) {
                    Spacer(Modifier.height(10.dp))
                    GPill("DAILY LIMIT REACHED", Color(0xFFE11D48))
                }
            }
        }

        SnCard {
            Text("Last 7 days", color = sn.ink, fontSize = 15.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            if (byDay.isEmpty()) {
                Text("No usage yet", color = sn.muted, fontSize = 14.sp)
            } else {
                GBarChart(
                    values = byDay.values.toList(),
                    labels = byDay.keys.map {
                        SimpleDateFormat("EEE", Locale.getDefault()).format(Date(it))
                    }
                )
            }
        }
        SnMintButton(
            text = "Refresh usage",
            onClick = { viewModel.refreshUsage() },
            modifier = Modifier.fillMaxWidth()
        )

        GSectionHeader("Schedules")
        SnCard(padding = 0) {
            ScheduleRow(
                icon = Icons.Rounded.MenuBook, title = "Study time",
                ruleKey = "study_schedule", rules = rules,
                defaultRange = "16:00-18:00",
                onToggle = { enabled, range ->
                    viewModel.setSchedule("study_schedule", enabled, range)
                },
                gateEnabled = connected,
                onEdit = { editingSchedule = "study_schedule" }
            )
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .height(1.dp).background(sn.divider))
            ScheduleRow(
                icon = Icons.Rounded.Bedtime, title = "Bedtime",
                ruleKey = "bedtime_schedule", rules = rules,
                defaultRange = "$bedtime-07:00",
                onToggle = { enabled, range ->
                    viewModel.setSchedule("bedtime_schedule", enabled, range)
                },
                gateEnabled = connected,
                onEdit = { navigate("bedtime") }
            )
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .height(1.dp).background(sn.divider))
            ScheduleRow(
                icon = Icons.Rounded.Schedule, title = "Break time",
                ruleKey = "break_schedule", rules = rules,
                defaultRange = "12:30-13:00",
                onToggle = { enabled, range ->
                    viewModel.setSchedule("break_schedule", enabled, range)
                },
                gateEnabled = connected,
                onEdit = { editingSchedule = "break_schedule" }
            )
        }

        GSectionHeader("Apps today")
        if (todayUsage.isEmpty()) {
            SnEmptyCard("No usage today")
        } else {
            SnCard {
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
    }

    if (showLimitSheet) {
        DailyLimitSheet(viewModel = viewModel, onDismiss = { showLimitSheet = false })
    }

    editingSchedule?.let { key ->
        val titles = mapOf(
            "study_schedule" to "Study time",
            "break_schedule" to "Break time"
        )
        val defaults = mapOf(
            "study_schedule" to "16:00-18:00",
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
    rules: List<SafetyRule>,
    defaultRange: String,
    gateEnabled: Boolean = true,
    onToggle: (Boolean, String) -> Unit,
    onEdit: () -> Unit
) {
    val sn = snPalette()
    val rule = rules.rule(ruleKey)
    val enabled = gateEnabled && rule?.enabled == true
    val range = rule?.value?.takeIf { it.contains("-") } ?: defaultRange
    val (start, end) = parseRange(range)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(sn.mint),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = sn.deep,
                modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).clickable(enabled = gateEnabled) { onEdit() }) {
            Text(title, color = sn.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (!gateEnabled) "No device connected"
                else if (enabled) "${snClock12(start)} – ${snClock12(end)}" else "Off",
                color = if (enabled) sn.deep else sn.muted, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        SnSwitch(
            checked = enabled, enabled = gateEnabled,
            onCheckedChange = { onToggle(it, range) }
        )
    }
}

// ------------------------------------------------------- Daily limit sheet
// Design dc_30: bottom sheet, handle, title + device, -/+ stepper around a
// 40sp value, slider 30 min–6 h, "when reached" row, Save/Cancel.
// One real daily limit exists (no school/weekend split, reminder not lock),
// so the segmented tabs are absent and the row says "Reminder".

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyLimitSheet(viewModel: ParentViewModel, onDismiss: () -> Unit) {
    val sn = snPalette()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val dev = rememberSnDevice(viewModel)
    var draft by remember(dailyLimit) { mutableStateOf(dailyLimit.coerceIn(30, 360)) }
    val sheetState = rememberModalBottomSheetState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sn.card,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier.padding(top = 12.dp).size(width = 40.dp, height = 5.dp)
                    .clip(RoundedCornerShape(3.dp)).background(sn.strongBorder)
            )
        }
    ) {
        Column(
            Modifier.fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Daily screen time", color = sn.ink, fontSize = 22.sp,
                    fontWeight = FontWeight.Bold)
                Text(dev.label, color = sn.muted, fontSize = 14.sp)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(sn.mint)
                        .clickable { draft = (draft - 15).coerceAtLeast(30) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Less time",
                        tint = sn.deep, modifier = Modifier.size(22.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(snDurationHm(draft.toLong()), color = sn.ink, fontSize = 40.sp,
                        fontWeight = FontWeight.Bold, lineHeight = 44.sp)
                    Text("per day", color = sn.muted, fontSize = 13.sp)
                }
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(sn.mint)
                        .clickable { draft = (draft + 15).coerceAtMost(360) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "More time",
                        tint = sn.deep, modifier = Modifier.size(22.dp))
                }
            }

            Column(Modifier.fillMaxWidth()) {
                Slider(
                    value = draft.toFloat(),
                    onValueChange = { draft = (it / 15).toInt() * 15 },
                    valueRange = 30f..360f, steps = 21,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White, activeTrackColor = sn.primary,
                        inactiveTrackColor = sn.segmented
                    ),
                    thumb = {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape)
                                .background(Color.White)
                                .border(3.dp, sn.primary, CircleShape)
                        )
                    }
                )
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("30 min", color = sn.muted, fontSize = 12.sp)
                    Text("6 h", color = sn.muted, fontSize = 12.sp)
                }
            }

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(sn.bg).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("When the limit is reached", color = sn.ink, fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold)
                    Text("Reminder on your child's phone", color = sn.muted, fontSize = 13.sp)
                }
                Text("Reminder", color = sn.deep, fontSize = 13.sp,
                    fontWeight = FontWeight.Bold)
            }

            Column(Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SnPrimaryButton(
                    text = "Save limit",
                    onClick = {
                        viewModel.setDailyLimit(draft)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                SnMintButton(
                    text = "Cancel", onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(), soft = true
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Bedtime
// Design dc_13: header, on/off card with moon + large switch, Starts/Ends
// cards, note, Save. The real rule is one daily window (bedtime_schedule);
// there is no per-day or lock/remind mode in the child enforcement, so the
// day circles and mode radios are absent rather than decorative.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BedtimeScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val sn = snPalette()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val bedtime by viewModel.bedtime.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val dev = rememberSnDevice(viewModel)
    val rule = rules.rule("bedtime_schedule")
    val savedRange = rule?.value?.takeIf { it.contains("-") } ?: "$bedtime-07:00"
    var enabled by remember(rule?.enabled, connected) {
        mutableStateOf(connected && rule?.enabled == true)
    }
    var start by remember(savedRange) { mutableStateOf(parseRange(savedRange).first) }
    var end by remember(savedRange) { mutableStateOf(parseRange(savedRange).second) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }

    SnScreen(gap = 16) {
        SnHeader("Bedtime", onBack = onBack, eyebrow = dev.label)
        StatusMessageCard(viewModel)
        if (!connected) SnEmptyCard("No device connected", "Pair a device to set bedtime.")

        SnCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(Color(0xFFEDE7FF)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bedtime, contentDescription = null,
                        tint = Color(0xFF5B21B6), modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (enabled) "Bedtime is on" else "Bedtime is off",
                        color = sn.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Every night", color = sn.muted, fontSize = 13.sp)
                }
                SnSwitch(
                    checked = enabled, enabled = connected, large = true,
                    onCheckedChange = { enabled = it }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SnCard(
                modifier = Modifier.weight(1f), radius = 20, padding = 14,
                onClick = if (connected) ({ pickingStart = true }) else null
            ) {
                Text("Starts", color = sn.muted, fontSize = 13.sp)
                Text(snClock12(start), color = sn.ink, fontSize = 26.sp,
                    fontWeight = FontWeight.Bold)
            }
            SnCard(
                modifier = Modifier.weight(1f), radius = 20, padding = 14,
                onClick = if (connected) ({ pickingStart = false }) else null
            ) {
                Text("Ends", color = sn.muted, fontSize = 13.sp)
                Text(snClock12(end), color = sn.ink, fontSize = 26.sp,
                    fontWeight = FontWeight.Bold)
            }
        }

        Text(
            "${dev.childName.ifBlank { "Your child" }} can see this schedule in " +
                "the Safenest app and ask you to unlock during bedtime.",
            color = sn.muted, fontSize = 13.sp, lineHeight = 19.sp
        )

        SnPrimaryButton(
            text = "Save bedtime",
            onClick = {
                viewModel.setSchedule("bedtime_schedule", enabled, "$start-$end")
                onBack()
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = connected, height = 56, radius = 18
        )
    }

    pickingStart?.let { isStart ->
        val current = if (isStart) start else end
        val state = rememberTimePickerState(
            initialHour = current.substringBefore(":").toIntOrNull() ?: 22,
            initialMinute = current.substringAfter(":").toIntOrNull() ?: 0,
            is24Hour = false
        )
        androidx.compose.material3.AlertDialog(
            shape = RoundedCornerShape(28.dp),
            containerColor = sn.card,
            onDismissRequest = { pickingStart = null },
            title = {
                Text(if (isStart) "Bedtime starts" else "Bedtime ends",
                    color = sn.ink, fontWeight = FontWeight.Bold)
            },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val value = String.format(Locale.US, "%02d:%02d", state.hour, state.minute)
                    if (isStart) start = value else end = value
                    pickingStart = null
                }) { Text("OK", color = sn.deep, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pickingStart = null }) {
                    Text("Cancel", color = sn.muted)
                }
            }
        )
    }
}

// ---------------------------------------------------------------- App rules
// Design dc_12 (Apps): header + Online pill, Overview/Apps/Time/Location
// tabs, Blocked apps + Unlock request stat cards, app rows (initial tile,
// name, sub, Allowed/Blocked, switch), transparency footer.
// Real wiring: switches write the synced "app_block" rule via
// ParentViewModel.setAppBlock (child reminds + alerts parent when a blocked
// app is used in its window); Blocked = all day (00:00-23:59) unless an
// existing scheduled range is shown. Unlock count = unread "Unlock
// requested" alerts. Sub-line is the package name (no synced per-app usage
// for the child exists, so no invented "x min today").

@Composable
fun AppRulesScreen(
    viewModel: ParentViewModel,
    onBack: () -> Unit,
    navigate: (String) -> Unit = {}
) {
    val sn = snPalette()
    val childApps by viewModel.syncedApps.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val online by viewModel.childOnline.collectAsStateWithLifecycle()
    val dev = rememberSnDevice(viewModel)
    var query by remember { mutableStateOf("") }

    val blocks = if (connected) parseAppBlocks(rules.ruleValue("app_block")) else emptyMap()
    val unlockRequests = alerts.count {
        !it.read && it.title.equals("Unlock requested", ignoreCase = true)
    }
    val visibleApps = childApps
        .filter {
            query.isBlank() || it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
        .sortedWith(
            compareByDescending<com.guardian.core.data.SyncedApp> {
                it.packageName in blocks
            }.thenBy { it.label.lowercase() }
        )

    SnScreen {
        SnHeader("Apps", onBack = onBack, eyebrow = dev.label) {
            SnOnlinePill(online, connected)
        }
        StatusMessageCard(viewModel)
        SnDeviceTabs(selected = "Apps", navigate = navigate)

        if (!connected) {
            SnEmptyCard("No device connected", "Pair a device to manage its apps.")
            SnPrimaryButton(
                text = "Pair a device",
                onClick = { navigate(Routes.PAIR) },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SnCard(modifier = Modifier.weight(1f), radius = 20, padding = 14) {
                    Text("${blocks.size}", color = sn.ink, fontSize = 24.sp,
                        fontWeight = FontWeight.Bold)
                    Text("Blocked apps", color = sn.muted, fontSize = 13.sp)
                }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFFFFEFD1))
                        .clickable { navigate(Routes.ALERTS) }
                        .padding(14.dp)
                ) {
                    Text("$unlockRequests", color = Color(0xFF7A4A00), fontSize = 24.sp,
                        fontWeight = FontWeight.Bold)
                    Text(
                        if (unlockRequests == 1) "Unlock request" else "Unlock requests",
                        color = Color(0xFF7A4A00), fontSize = 13.sp
                    )
                }
            }

            if (childApps.isEmpty()) {
                SnEmptyCard("No apps yet", "Sync to load this device's apps.")
                SnPrimaryButton(
                    text = "Sync apps",
                    onClick = { viewModel.sendCommand("REQUEST_SYNC", "apps") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = online
                )
            } else {
                OutlinedTextField(
                    shape = RoundedCornerShape(14.dp),
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Search apps") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = sn.muted)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (visibleApps.isEmpty()) {
                    SnEmptyCard("No apps match \"$query\"")
                } else {
                    SnCard(padding = 0) {
                        visibleApps.forEachIndexed { index, app ->
                            if (index > 0) {
                                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                    .height(1.dp).background(sn.divider))
                            }
                            val label = app.label.ifBlank { app.packageName }
                            val range = blocks[app.packageName]
                            val blocked = range != null
                            val palette = snAppPalette(label)
                            Row(
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                                        .background(palette.first),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        label.trim().firstOrNull()?.uppercase() ?: "A",
                                        color = palette.second, fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(label, color = sn.ink, fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (blocked && range != "00:00-23:59")
                                            "Blocked ${range!!.replace("-", "–")}"
                                        else app.packageName,
                                        color = sn.muted, fontSize = 13.sp, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        viewModel.openChildApp(app.packageName, label)
                                        navigate(Routes.SCREEN_SHARE)
                                    },
                                    enabled = online
                                ) {
                                    Text("Open", color = sn.deep, fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    if (blocked) "Blocked" else "Allowed",
                                    color = if (blocked) Color(0xFFB4233A)
                                        else Color(0xFF166534),
                                    fontSize = 12.sp, fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(8.dp))
                                SnSwitch(
                                    checked = !blocked,
                                    enabled = connected,
                                    onCheckedChange = { allowed ->
                                        viewModel.setAppBlock(
                                            app.packageName, label,
                                            if (allowed) null else "00:00-23:59"
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
                SnMintButton(
                    text = "Sync apps",
                    onClick = { viewModel.sendCommand("REQUEST_SYNC", "apps") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = online
                )
            }
        }

        Text(
            "${dev.childName.ifBlank { "Your child" }} gets a reminder, and you " +
                "get an alert, when a blocked app is used.",
            color = sn.muted, fontSize = 12.sp, lineHeight = 18.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun snAppPalette(label: String): Pair<Color, Color> {
    val palettes = listOf(
        Color(0xFFFDE4E7) to Color(0xFFB4233A),
        Color(0xFFFFEFD1) to Color(0xFF8A5200),
        Color(0xFFE4E9FF) to Color(0xFF3730A3),
        Color(0xFFDDF1EE) to Color(0xFF0B4F4A),
        Color(0xFFEDE7FF) to Color(0xFF5B21B6),
        Color(0xFFDDF3E6) to Color(0xFF166534)
    )
    return palettes[(label.hashCode() and Int.MAX_VALUE) % palettes.size]
}

/** Existing route entry: Apps is the AppRules design screen. */
@Composable
fun AppsScreen(
    viewModel: ParentViewModel,
    onBack: () -> Unit,
    navigate: (String) -> Unit = {}
) {
    AppRulesScreen(viewModel = viewModel, onBack = onBack, navigate = navigate)
}

@Composable
fun AppIcon(packageName: String, sizeDp: Int = 40) {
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
