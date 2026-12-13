package com.guardian.parental.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.LocationRecord
import com.guardian.core.data.PairedDevice
import com.guardian.core.data.SafetyAlert
import com.guardian.core.data.SafetyRule
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.designsystem.EmptyState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianStrings
import com.guardian.core.designsystem.LocationCard
import com.guardian.core.designsystem.PermissionStatusCard
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.SettingToggleRow
import com.guardian.core.logic.Format
import com.guardian.parental.viewmodel.ParentViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/*
 * v1.3.0 premium parent screens + local helpers. Helpers are intentionally
 * local to the parent UI so this workstream does not depend on component
 * signatures owned by parallel workstreams.
 */

internal val GuardianBlue = Color(0xFF2F7CF6)

/** Localized label: GuardianStrings first, honest EN/BN fallback if untranslated. */
internal fun tr(lang: String, key: String, en: String, bn: String): String {
    val fromStrings = runCatching { GuardianStrings.t(lang, key) }.getOrNull()
    return if (!fromStrings.isNullOrBlank() && fromStrings != key) fromStrings
    else if (lang == "bn") bn else en
}

internal fun List<SafetyRule>.rule(key: String): SafetyRule? = firstOrNull { it.ruleKey == key }
internal fun List<SafetyRule>.ruleValue(key: String): String = rule(key)?.value.orEmpty()

internal data class SafeZone(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val arrivalAlert: Boolean,
    val departureAlert: Boolean
)

internal fun parseSafeZones(value: String): List<SafeZone> = value.lines()
    .map { it.trim() }.filter { it.isNotBlank() }
    .mapNotNull { line ->
        val p = line.split("|")
        if (p.size < 4) return@mapNotNull null
        val lat = p[1].toDoubleOrNull() ?: return@mapNotNull null
        val lng = p[2].toDoubleOrNull() ?: return@mapNotNull null
        SafeZone(
            name = p[0], latitude = lat, longitude = lng,
            radiusMeters = p[3].toIntOrNull() ?: 200,
            arrivalAlert = p.getOrNull(4) == "1",
            departureAlert = p.getOrNull(5) == "1"
        )
    }

/** app_block lines "package|HH:mm-HH:mm" -> package to range. */
internal fun parseAppBlocks(value: String): Map<String, String> = value.lines()
    .map { it.trim() }.filter { it.contains("|") }
    .associate { it.substringBefore("|") to it.substringAfter("|") }

internal fun isDeviceOnline(device: PairedDevice?): Boolean =
    device != null && !device.revoked && device.lastSyncMillis > 0 &&
        System.currentTimeMillis() - device.lastSyncMillis < 10 * 60 * 1000

internal fun greetingForHour(lang: String): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> tr(lang, "good_morning", "Good morning", "শুভ সকাল")
        hour < 17 -> tr(lang, "good_afternoon", "Good afternoon", "শুভ অপরাহ্ন")
        else -> tr(lang, "good_evening", "Good evening", "শুভ সন্ধ্যা")
    }
}

internal fun isImportantAlert(alert: SafetyAlert): Boolean =
    alert.type == "SOS" || alert.type == "SAFETY"

internal fun alertIcon(type: String): ImageVector = when (type) {
    "SOS" -> Icons.Outlined.WarningAmber
    "BATTERY" -> Icons.Outlined.ErrorOutline
    "LOCATION" -> Icons.Outlined.LocationOn
    "SCREEN_TIME" -> Icons.Outlined.AccessTime
    "SYNC" -> Icons.Outlined.Sync
    "SAFETY" -> Icons.Outlined.Shield
    else -> Icons.Outlined.Notifications
}

internal fun alertColor(type: String): Color = when (type) {
    "SOS" -> GuardianColors.Danger
    "SAFETY" -> GuardianColors.Warning
    "LOCATION" -> GuardianBlue
    "SCREEN_TIME" -> GuardianColors.Accent
    else -> GuardianColors.SecondaryAccent
}

@Composable
internal fun GPill(text: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.background(color.copy(alpha = 0.15f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

/** Real command status pill: Pending / Processing / Completed / Failed. */
@Composable
internal fun GCommandPill(status: String) {
    val color = when (status) {
        "Completed" -> GuardianColors.Success
        "Failed" -> GuardianColors.Danger
        "Processing" -> GuardianBlue
        else -> GuardianColors.Warning
    }
    GPill(status.ifBlank { "Pending" }, color)
}

@Composable
internal fun GSectionHeader(title: String, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            title, style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
        )
        if (actionText != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionText) }
        }
    }
}

@Composable
internal fun GAvatar(name: String?, sizeDp: Int = 44) {
    val initial = name?.trim()?.firstOrNull()?.uppercase() ?: "P"
    Box(
        Modifier.size(sizeDp.dp)
            .background(
                Brush.linearGradient(listOf(GuardianBlue, GuardianColors.Accent)),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(initial, color = Color.White, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun GQuickCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.size(40.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = title, tint = color, modifier = Modifier.size(22.dp)) }
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun GToolItem(title: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(72.dp).clickable { onClick() }.padding(vertical = 6.dp)
    ) {
        Box(
            Modifier.size(52.dp).background(color.copy(alpha = 0.15f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = title, tint = color, modifier = Modifier.size(26.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun GProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = GuardianBlue,
    center: @Composable () -> Unit
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.10f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(track, -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(
                color, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft, arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        center()
    }
}

/** Canvas bar chart with labels underneath. Values are minutes. */
@Composable
internal fun GBarChart(values: List<Long>, labels: List<String>, modifier: Modifier = Modifier) {
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            if (values.isEmpty()) return@Canvas
            val maxValue = (values.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
            val slot = size.width / values.size
            val barWidth = slot * 0.55f
            values.forEachIndexed { index, value ->
                val barHeight = ((value.toFloat() / maxValue) * (size.height - 12f)).coerceAtLeast(4f)
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(GuardianBlue, GuardianColors.SecondaryAccent)),
                    topLeft = Offset(index * slot + (slot - barWidth) / 2f, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { label ->
                Text(
                    label, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun GAppUsageRow(label: String, minutes: Long, maxMinutes: Long, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            Text(Format.durationMinutes(minutes), fontWeight = FontWeight.Bold, color = GuardianBlue)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { if (maxMinutes <= 0) 0f else (minutes.toFloat() / maxMinutes).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
            color = GuardianBlue
        )
    }
}

@Composable
internal fun StatusMessageCard(viewModel: ParentViewModel) {
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    if (statusMessage != null) {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(statusMessage!!, Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { viewModel.clearStatusMessage() }) { Text("Dismiss") }
            }
        }
    }
}

internal fun parseRange(range: String): Pair<String, String> {
    val parts = range.split("-")
    val start = parts.getOrNull(0)?.trim()?.takeIf { it.matches(Regex("\\d{2}:\\d{2}")) } ?: "21:00"
    val end = parts.getOrNull(1)?.trim()?.takeIf { it.matches(Regex("\\d{2}:\\d{2}")) } ?: "07:00"
    return start to end
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeRangeDialog(
    title: String,
    initialRange: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val (initialStart, initialEnd) = remember(initialRange) { parseRange(initialRange) }
    var start by remember { mutableStateOf(initialStart) }
    var end by remember { mutableStateOf(initialEnd) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Choose the hours this applies on the child device.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(text = "From $start", onClick = { pickingStart = true },
                        modifier = Modifier.weight(1f))
                    SecondaryButton(text = "To $end", onClick = { pickingStart = false },
                        modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave("$start-$end") }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    pickingStart?.let { isStart ->
        val current = if (isStart) start else end
        val hour = current.substringBefore(":").toIntOrNull() ?: 21
        val minute = current.substringAfter(":").toIntOrNull() ?: 0
        val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickingStart = null },
            title = { Text(if (isStart) "Start time" else "End time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val value = String.format(Locale.US, "%02d:%02d", state.hour, state.minute)
                    if (isStart) start = value else end = value
                    pickingStart = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingStart = null }) { Text("Cancel") } }
        )
    }
}

internal fun openMaps(context: android.content.Context, latitude: Double, longitude: Double, label: String) {
    val uri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude(${Uri.encode(label)})")
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (e: Exception) {
        // No maps app installed; coordinates stay visible in the UI.
    }
}

// ---------------------------------------------------------------- Internet

@Composable
fun InternetControlScreen(viewModel: ParentViewModel, onBack: () -> Unit, navigate: (String) -> Unit = {}) {
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val paused = rules.ruleValue("internet_pause") == "on"
    val lastCommand = commands.firstOrNull { it.type == "INTERNET_PAUSE" }
    val device = devices.filter { it.paired && !it.revoked }
        .firstOrNull { it.deviceId == activeId } ?: devices.firstOrNull { it.paired && !it.revoked }
    var confirmPause by remember { mutableStateOf<Boolean?>(null) }

    ScreenScaffold(title = "Internet control", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StatusMessageCard(viewModel)
            SectionCard {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                ) {
                    Box(
                        Modifier.size(84.dp).background(
                            (if (paused) GuardianColors.Warning else GuardianColors.Success)
                                .copy(alpha = 0.15f), CircleShape
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (paused) Icons.Outlined.WifiOff else Icons.Outlined.Wifi,
                            contentDescription = null,
                            tint = if (paused) GuardianColors.Warning else GuardianColors.Success,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (paused) "Internet paused" else "Internet is on",
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold
                    )
                    Text(
                        device?.let { "On ${it.deviceName}" } ?: "No child device paired yet",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    GPill(
                        if (paused) "PAUSED" else "ACTIVE",
                        if (paused) GuardianColors.Warning else GuardianColors.Success
                    )
                    if (lastCommand != null) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Last request ${Format.relativeTime(lastCommand.createdAtMillis, System.currentTimeMillis())}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.width(8.dp))
                            GCommandPill(lastCommand.status)
                        }
                    }
                }
            }
            if (paused) {
                PremiumButton(
                    text = "Resume internet",
                    onClick = { confirmPause = false },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.Wifi
                )
            } else {
                PremiumButton(
                    text = "Pause internet",
                    onClick = { confirmPause = true },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.WifiOff
                )
            }
            SectionCard {
                Text("How this works", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Pausing saves the internet_pause rule and sends a visible command to the " +
                        "child device. Enforcement happens on the child device (it is never " +
                        "hidden there) and the status above only changes once the rule is " +
                        "saved; the command pill shows whether the child device has " +
                        "confirmed yet. If the child device is offline, the pause applies " +
                        "when it next syncs.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            GQuickCard(
                title = "Website filter",
                subtitle = "Block categories and specific websites",
                icon = Icons.Outlined.FilterAlt,
                color = GuardianColors.Accent,
                modifier = Modifier.fillMaxWidth()
            ) { navigate(Routes.FILTER) }
            GQuickCard(
                title = "Remote commands",
                subtitle = "See every request and its real status",
                icon = Icons.Outlined.Router,
                color = GuardianBlue,
                modifier = Modifier.fillMaxWidth()
            ) { navigate(Routes.COMMANDS) }
        }
    }

    confirmPause?.let { pause ->
        ConfirmationDialog(
            title = if (pause) "Pause internet?" else "Resume internet?",
            message = if (pause) {
                "Internet access will be paused on ${device?.deviceName ?: "the child device"}. " +
                    "The pause is visible on the child device and you can resume anytime."
            } else {
                "Internet access will be turned back on for ${device?.deviceName ?: "the child device"}."
            },
            confirmText = if (pause) "Pause" else "Resume",
            onConfirm = {
                viewModel.setInternetPause(pause)
                confirmPause = null
            },
            onDismiss = { confirmPause = null }
        )
    }
}

// ----------------------------------------------------------------- Reports

@Composable
fun ReportsScreen(viewModel: ParentViewModel, navigate: (String) -> Unit = {}) {
    val context = LocalContext.current
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val weekUsage by viewModel.weekUsage.collectAsStateWithLifecycle()
    val syncedApps by viewModel.syncedApps.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(1) } // Daily / Weekly / Monthly

    LaunchedEffect(Unit) { viewModel.refreshUsage() }
    val report = viewModel.weeklyReport

    val periodUsage = when (tab) {
        0 -> todayUsage
        else -> weekUsage
    }
    val totalMinutes = periodUsage.sumOf { it.foregroundMillis } / 60000
    val byApp = periodUsage.groupBy { it.appLabel.ifBlank { it.packageName } }
        .mapValues { (_, entries) -> entries.sumOf { it.foregroundMillis } / 60000 }
        .entries.sortedByDescending { it.value }
    val maxAppMinutes = byApp.firstOrNull()?.value ?: 0L
    val dayLabels = report.dailyMinutes.map {
        SimpleDateFormat("EEE", Locale.getDefault()).format(Date(it.first))
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.BarChart, contentDescription = null, tint = GuardianBlue)
            Spacer(Modifier.width(8.dp))
            Text(
                tr(lang, "nav_reports", "Reports", "রিপোর্ট"),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold
            )
        }
        StatusMessageCard(viewModel)
        TabRow(selectedTabIndex = tab) {
            listOf("Daily", "Weekly", "Monthly").forEachIndexed { index, label ->
                Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) })
            }
        }
        if (tab == 2) {
            Text(
                "Monthly totals use the usage history available on this device " +
                    "(currently the last 7 days). Nothing is estimated.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when (tab) {
                            0 -> "Screen time today"
                            1 -> "Screen time, last 7 days"
                            else -> "Screen time, available history"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        if (periodUsage.isEmpty()) "Unavailable" else Format.durationMinutes(totalMinutes),
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Daily limit ${Format.durationMinutes(dailyLimit.toLong())}" +
                            if (viewModel.hasUsageAccess) " • real UsageStats data"
                            else " • grant usage access for real data",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                GProgressRing(
                    progress = if (dailyLimit <= 0) 0f
                    else (report.todayMinutes.toFloat() / dailyLimit).coerceIn(0f, 1f),
                    modifier = Modifier.size(92.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(Format.durationMinutes(report.todayMinutes), fontWeight = FontWeight.Bold)
                        Text("today", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (report.dailyMinutes.isNotEmpty() && tab != 0) {
                Spacer(Modifier.height(14.dp))
                GBarChart(values = report.dailyMinutes.map { it.second }, labels = dayLabels)
            }
        }

        GSectionHeader("Most used apps", "Screen time") { navigate(Routes.SCREEN_TIME) }
        SectionCard {
            if (byApp.isEmpty()) {
                Text(
                    if (syncedApps.isEmpty()) {
                        "No app usage synced yet. Usage appears here once the child device " +
                            "shares it or usage access is granted on this phone."
                    } else {
                        "${syncedApps.size} apps are synced from the child device, but no " +
                            "usage time has been recorded for this period yet."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                byApp.take(8).forEach { (label, minutes) ->
                    GAppUsageRow(label, minutes, maxAppMinutes)
                }
            }
        }

        GSectionHeader("Weekly report")
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = GuardianColors.Warning)
                Spacer(Modifier.width(10.dp))
                Text("This week at a glance", fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            ReportRow("Week total", Format.durationMinutes(report.weekTotalMinutes))
            ReportRow("Daily average", Format.durationMinutes(report.averageDailyMinutes))
            ReportRow("Most used", report.mostUsedApp?.let {
                "$it (${Format.durationMinutes(report.mostUsedMinutes)})"
            } ?: "Unavailable")
            ReportRow("Days over limit", "${report.daysOverLimit}")
            ReportRow("Alerts this week", "${report.alertCount} (${report.importantAlertCount} important)")
            ReportRow(
                "Location updates",
                if (report.locationCount == 0) "None recorded"
                else "${report.locationCount} • last ${Format.relativeTime(report.lastLocationMillis, System.currentTimeMillis())}"
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PremiumButton(
                    text = "Share summary",
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Guardian weekly report")
                            putExtra(Intent.EXTRA_TEXT, report.summaryText)
                        }
                        try {
                            context.startActivity(Intent.createChooser(intent, "Share weekly report"))
                        } catch (e: Exception) {
                            // No share target; summary remains visible above.
                        }
                    },
                    modifier = Modifier.weight(1f),
                    icon = Icons.Outlined.Share
                )
                SecondaryButton(
                    text = "Message child",
                    onClick = { viewModel.sendMessage(report.summaryText) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        GSectionHeader("Activity history", "Commands") { navigate(Routes.COMMANDS) }
        SectionCard {
            if (commands.isEmpty() && alerts.isEmpty()) {
                Text("No activity yet. Commands and alerts will appear here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                commands.take(5).forEach { command ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(command.type, fontWeight = FontWeight.SemiBold)
                            Text(
                                Format.relativeTime(command.createdAtMillis, System.currentTimeMillis()),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        GCommandPill(command.status)
                    }
                }
                alerts.take(5).forEach { alert ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(alertIcon(alert.type), contentDescription = null,
                            tint = alertColor(alert.type), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(alert.title, fontWeight = FontWeight.SemiBold)
                            Text(
                                Format.relativeTime(alert.createdAtMillis, System.currentTimeMillis()),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (!alert.read) GPill("NEW", GuardianColors.SecondaryAccent)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ReportRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

// ------------------------------------------------------------ Notifications

@Composable
fun NotificationsCenterScreen(viewModel: ParentViewModel, navigate: (String) -> Unit = {}) {
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(0) } // All / Important / Unread
    val visible = when (filter) {
        1 -> alerts.filter { isImportantAlert(it) }
        2 -> alerts.filter { !it.read }
        else -> alerts
    }
    // Opening Notifications marks what is shown as read — permanently.
    LaunchedEffect(alerts.map { it.id }) {
        if (alerts.any { !it.read }) viewModel.markAllAlertsRead()
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr(lang, "nav_notifications", "Notifications", "নোটিফিকেশন"),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (alerts.isNotEmpty()) {
                TextButton(onClick = { viewModel.clearAllAlerts() }) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear all")
                }
            }
        }
        Text(
            "Guardian alerts only: SOS, battery, location, screen time, sync and safety. " +
                "Guardian never intercepts notifications from other apps.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Important", "Unread").forEachIndexed { index, label ->
                FilterChip(
                    selected = filter == index,
                    onClick = { filter = index },
                    label = {
                        Text(
                            when (index) {
                                1 -> "$label (${alerts.count { isImportantAlert(it) }})"
                                2 -> "$label (${alerts.count { !it.read }})"
                                else -> "$label (${alerts.size})"
                            }
                        )
                    }
                )
            }
        }
        if (visible.isEmpty()) {
            EmptyState(
                when (filter) {
                    1 -> "No important alerts"
                    2 -> "All caught up"
                    else -> "No notifications"
                },
                "Safety alerts from Guardian will appear here."
            )
        } else {
            visible.forEach { alert ->
                SectionCard(onClick = { viewModel.markAlertRead(alert.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).background(
                                alertColor(alert.type).copy(alpha = 0.15f), RoundedCornerShape(13.dp)
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(alertIcon(alert.type), contentDescription = alert.type,
                                tint = alertColor(alert.type), modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(alert.title,
                                fontWeight = if (alert.read) FontWeight.Normal else FontWeight.Bold)
                            Text(alert.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${alert.type} • ${Format.relativeTime(alert.createdAtMillis, System.currentTimeMillis())}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (isImportantAlert(alert)) GPill("IMPORTANT", GuardianColors.Danger)
                            if (!alert.read) {
                                Spacer(Modifier.height(6.dp))
                                Box(Modifier.size(9.dp)
                                    .background(GuardianBlue, CircleShape))
                            }
                            IconButton(onClick = { viewModel.deleteAlert(alert.id) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Delete notification",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ---------------------------------------------------------- Location safety

@Composable
fun LocationSafetyScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val sharing by viewModel.locationSharingEnabled.collectAsStateWithLifecycle()
    val latest by viewModel.latestLocation.collectAsStateWithLifecycle()
    val history by viewModel.recentLocations.collectAsStateWithLifecycle()
    val retention by viewModel.locationRetentionDays.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val zones = parseSafeZones(rules.ruleValue("geofence_zones"))
    var permissionGranted by remember { mutableStateOf(viewModel.hasLocationPermission) }
    var showAddZone by remember { mutableStateOf(false) }
    var zoneToRemove by remember { mutableStateOf<SafeZone?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionGranted = result.values.any { it }
        if (permissionGranted) viewModel.refreshLocation()
    }

    ScreenScaffold(title = "Location & safe zones", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Consent-based location sharing. The child device controls its own sharing " +
                    "toggle and Android permission; Guardian never bypasses them.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StatusMessageCard(viewModel)
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Location status", fontWeight = FontWeight.Bold)
                        Text(
                            when {
                                latest == null -> "No location received yet"
                                else -> "Last update ${Format.relativeTime(latest!!.recordedAtMillis, System.currentTimeMillis())}"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GPill(
                        if (sharing) "SHARING ON" else "SHARING OFF",
                        if (sharing) GuardianColors.Success else GuardianColors.Warning
                    )
                }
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
                    icon = Icons.Outlined.LocationOn
                )
                SecondaryButton(
                    text = "Open in Maps",
                    onClick = {
                        latest?.let { openMaps(context, it.latitude, it.longitude, "Guardian") }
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

            GSectionHeader("Safe zones", "Add zone") { showAddZone = true }
            if (zones.isEmpty()) {
                SectionCard {
                    Text(
                        "No safe zones yet. Add Home or School to get arrival and " +
                            "departure alerts when the child device syncs its location.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                zones.forEach { zone ->
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(44.dp).background(
                                    GuardianBlue.copy(alpha = 0.15f), RoundedCornerShape(13.dp)
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.Place, contentDescription = null,
                                    tint = GuardianBlue, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(zone.name, fontWeight = FontWeight.Bold)
                                Text(
                                    String.format(Locale.US, "%.5f, %.5f • %dm radius",
                                        zone.latitude, zone.longitude, zone.radiusMeters),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = {
                                openMaps(context, zone.latitude, zone.longitude, zone.name)
                            }) {
                                Icon(Icons.Outlined.Map, contentDescription = "Open ${zone.name} in Maps")
                            }
                            IconButton(onClick = { zoneToRemove = zone }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove ${zone.name}",
                                    tint = GuardianColors.Danger)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Arrival alert", Modifier.weight(1f))
                            Switch(
                                checked = zone.arrivalAlert,
                                onCheckedChange = {
                                    viewModel.addSafeZone(zone.name, zone.latitude, zone.longitude,
                                        zone.radiusMeters, it, zone.departureAlert)
                                }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Departure alert", Modifier.weight(1f))
                            Switch(
                                checked = zone.departureAlert,
                                onCheckedChange = {
                                    viewModel.addSafeZone(zone.name, zone.latitude, zone.longitude,
                                        zone.radiusMeters, zone.arrivalAlert, it)
                                }
                            )
                        }
                    }
                }
            }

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

            GSectionHeader("Location history")
            if (history.isEmpty()) {
                Text("No locations recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val byDay = history.groupBy {
                    SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault()).format(Date(it.recordedAtMillis))
                }
                byDay.forEach { (day, records) ->
                    Text(day, fontWeight = FontWeight.Bold, color = GuardianBlue,
                        style = MaterialTheme.typography.labelLarge)
                    records.forEach { record ->
                        LocationHistoryRow(record) {
                            openMaps(context, record.latitude, record.longitude, "Guardian")
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showAddZone) {
        AddSafeZoneDialog(
            latest = latest,
            onDismiss = { showAddZone = false },
            onSave = { name, lat, lng, radius, arrival, departure ->
                viewModel.addSafeZone(name, lat, lng, radius, arrival, departure)
                showAddZone = false
            }
        )
    }
    zoneToRemove?.let { zone ->
        ConfirmationDialog(
            title = "Remove safe zone?",
            message = "\"${zone.name}\" will be removed and its alerts will stop.",
            confirmText = "Remove",
            onConfirm = {
                viewModel.removeSafeZone(zone.name)
                zoneToRemove = null
            },
            onDismiss = { zoneToRemove = null }
        )
    }
}

@Composable
private fun LocationHistoryRow(record: LocationRecord, onOpenMaps: () -> Unit) {
    SectionCard(onClick = onOpenMaps) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = GuardianBlue)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    String.format(Locale.US, "%.5f, %.5f", record.latitude, record.longitude),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Accuracy ±${record.accuracyMeters.toInt()}m • " +
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(record.recordedAtMillis)) +
                        " • ${Format.relativeTime(record.recordedAtMillis, System.currentTimeMillis())}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Icon(Icons.Outlined.Map, contentDescription = "Open in Maps",
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AddSafeZoneDialog(
    latest: LocationRecord?,
    onDismiss: () -> Unit,
    onSave: (String, Double, Double, Int, Boolean, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var latText by remember { mutableStateOf(latest?.latitude?.toString() ?: "") }
    var lngText by remember { mutableStateOf(latest?.longitude?.toString() ?: "") }
    var radius by remember { mutableStateOf(200f) }
    var arrival by remember { mutableStateOf(true) }
    var departure by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add safe zone", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Name (e.g. Home, School)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                if (latest != null) {
                    SecondaryButton(
                        text = "Use last known location",
                        onClick = {
                            latText = latest.latitude.toString()
                            lngText = latest.longitude.toString()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        "No location received yet — enter coordinates manually, or update " +
                            "location first and come back.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = latText, onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f), singleLine = true
                    )
                    OutlinedTextField(
                        value = lngText, onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f), singleLine = true
                    )
                }
                Text("Radius: ${radius.toInt()} m", fontWeight = FontWeight.SemiBold)
                Slider(
                    value = radius, onValueChange = { radius = it },
                    valueRange = 50f..2000f, steps = 38
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Arrival alert", Modifier.weight(1f))
                    Switch(checked = arrival, onCheckedChange = { arrival = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Departure alert", Modifier.weight(1f))
                    Switch(checked = departure, onCheckedChange = { departure = it })
                }
                if (error != null) Text(error!!, color = GuardianColors.Danger)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val lat = latText.toDoubleOrNull()
                val lng = lngText.toDoubleOrNull()
                when {
                    name.isBlank() -> error = "Give the zone a name."
                    lat == null || lat !in -90.0..90.0 -> error = "Latitude must be between -90 and 90."
                    lng == null || lng !in -180.0..180.0 -> error = "Longitude must be between -180 and 180."
                    else -> onSave(name.trim(), lat, lng, radius.toInt(), arrival, departure)
                }
            }) { Text("Save zone") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------------------ Rewards

@Composable
fun RewardsScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val points = rules.ruleValue("reward_points").toIntOrNull() ?: 0
    val redeemMinutes = rules.ruleValue("reward_redeem").toIntOrNull() ?: 0
    val extraMinutes = rules.ruleValue("extra_minutes").toIntOrNull() ?: 0
    var showCustom by remember { mutableStateOf(false) }
    var confirmApprove by remember { mutableStateOf(false) }

    ScreenScaffold(title = "Rewards", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StatusMessageCard(viewModel)
            SectionCard {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                ) {
                    Box(
                        Modifier.size(84.dp).background(
                            GuardianColors.Warning.copy(alpha = 0.16f), CircleShape
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.EmojiEvents, contentDescription = null,
                            tint = GuardianColors.Warning, modifier = Modifier.size(42.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("$points", style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold)
                    Text("reward points", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (extraMinutes > 0) {
                        Spacer(Modifier.height(8.dp))
                        GPill("+$extraMinutes EXTRA MINUTES GRANTED", GuardianColors.Success)
                    }
                }
            }

            if (redeemMinutes > 0) {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CardGiftcard, contentDescription = null,
                            tint = GuardianColors.Accent)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Redeem request waiting", fontWeight = FontWeight.Bold)
                            Text(
                                "Your child asked to redeem points for " +
                                    "$redeemMinutes extra minutes.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        GPill("PENDING", GuardianColors.Warning)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PremiumButton(
                            text = "Approve +$redeemMinutes min",
                            onClick = { confirmApprove = true },
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.CheckCircle
                        )
                        SecondaryButton(
                            text = "Decline",
                            onClick = { viewModel.rejectRedeem() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            GSectionHeader("Award points")
            SectionCard {
                Text(
                    "Award points for homework, chores, reading or keeping to screen-time " +
                        "limits. Points sync to the child device and can be redeemed for " +
                        "extra minutes with your approval.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PremiumButton(
                        text = "+10 points",
                        onClick = { viewModel.awardPoints(10) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.Star
                    )
                    PremiumButton(
                        text = "+20 points",
                        onClick = { viewModel.awardPoints(20) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Outlined.Star
                    )
                }
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Custom amount",
                    onClick = { showCustom = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SectionCard {
                Text("How redeeming works", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "When your child requests extra time, the request appears here as " +
                        "Pending. Approving adds those minutes to today's limit; declining " +
                        "clears the request. Nothing is granted automatically.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showCustom) {
        var amountText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCustom = false },
            title = { Text("Award custom points", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() }.take(5) },
                    label = { Text("Points") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val amount = amountText.toIntOrNull() ?: 0
                    if (amount > 0) viewModel.awardPoints(amount)
                    showCustom = false
                }) { Text("Award") }
            },
            dismissButton = { TextButton(onClick = { showCustom = false }) { Text("Cancel") } }
        )
    }
    if (confirmApprove) {
        ConfirmationDialog(
            title = "Approve redeem?",
            message = "$redeemMinutes extra minutes will be added to today's screen-time limit.",
            confirmText = "Approve",
            onConfirm = {
                viewModel.approveRedeem()
                confirmApprove = false
            },
            onDismiss = { confirmApprove = false }
        )
    }
}

// ------------------------------------------------------------ Website filter

// Only categories the child filter actually enforces (built-in sample lists).
private val filterCategories = listOf(
    "adult" to "Adult content",
    "gambling" to "Gambling",
    "social" to "Social media"
)

@Composable
fun WebsiteFilterScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val selected = rules.ruleValue("filter_categories")
        .split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    val domains = rules.ruleValue("blocked_domains")
        .lines().map { it.trim() }.filter { it.isNotBlank() }
    var newDomain by remember { mutableStateOf("") }
    var domainError by remember { mutableStateOf<String?>(null) }
    val configured = selected.isNotEmpty() || domains.isNotEmpty()

    ScreenScaffold(title = "Website filter", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StatusMessageCard(viewModel)
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).background(
                            GuardianColors.Accent.copy(alpha = 0.15f), RoundedCornerShape(15.dp)
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.VpnLock, contentDescription = null,
                            tint = GuardianColors.Accent, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Filter status", fontWeight = FontWeight.Bold)
                        Text(
                            if (configured) {
                                "${selected.size} categories • ${domains.size} blocked sites saved"
                            } else {
                                "No filter configured yet"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GPill(
                        if (configured) "CONFIGURED" else "NOT SET UP",
                        if (configured) GuardianColors.Success else GuardianColors.Warning
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Honest status: these rules are saved and synced, but filtering only " +
                        "runs on the child device after the child approves Guardian's " +
                        "filter (VPN) consent there. Android always shows that consent " +
                        "dialog and a persistent VPN indicator — filtering is never silent. " +
                        "Category lists are small built-in samples, not a commercial " +
                        "blocklist — add exact websites below for anything specific.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            GSectionHeader("Block categories")
            SectionCard {
                filterCategories.forEach { (key, label) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Public, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = key in selected,
                            onCheckedChange = { on ->
                                val updated = if (on) selected + key else selected - key
                                viewModel.setFilter(updated.toList(), domains)
                            }
                        )
                    }
                }
            }

            GSectionHeader("Blocked websites")
            SectionCard {
                if (domains.isEmpty()) {
                    Text("No specific websites blocked yet.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                } else {
                    domains.forEach { domain ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Block, contentDescription = null,
                                tint = GuardianColors.Danger, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(domain, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            IconButton(onClick = {
                                viewModel.setFilter(selected.toList(), domains - domain)
                            }) {
                                Icon(Icons.Outlined.Delete,
                                    contentDescription = "Unblock $domain",
                                    tint = GuardianColors.Danger)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedTextField(
                    value = newDomain,
                    onValueChange = { newDomain = it; domainError = null },
                    label = { Text("Website (e.g. example.com)") },
                    leadingIcon = { Icon(Icons.Outlined.Language, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                if (domainError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(domainError!!, color = GuardianColors.Danger)
                }
                Spacer(Modifier.height(10.dp))
                PremiumButton(
                    text = "Block website",
                    onClick = {
                        val cleaned = newDomain.trim().lowercase()
                            .removePrefix("https://").removePrefix("http://")
                            .removePrefix("www.").substringBefore("/")
                        when {
                            !cleaned.contains(".") || cleaned.contains(" ") ||
                                cleaned.length < 4 ->
                                domainError = "Enter a valid website like example.com."
                            cleaned in domains -> domainError = "$cleaned is already blocked."
                            else -> {
                                viewModel.setFilter(selected.toList(), domains + cleaned)
                                newDomain = ""
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.Add
                )
            }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = GuardianBlue)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Changes apply on the child device at its next sync. Browsing " +
                            "history is not collected or shown here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
