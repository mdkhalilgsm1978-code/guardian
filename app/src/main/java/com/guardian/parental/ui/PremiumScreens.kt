package com.guardian.parental.ui

import android.content.Intent
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.luminance
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.border
import android.net.Uri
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
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianStrings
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

internal val GuardianBlue = GuardianColors.Primary

// ---------------------------------------------------------------------------
// Safenest design chrome (dc designs, 390x844): bg #F4F8F7, ink #10211E,
// muted #5B6B67, primary #0F766E, deep #0B4F4A, mint #DDF1EE, card border
// #DDE7E4, divider #E6EEEC, strong border #C9D8D4, orange #F59E0B.
// Light values match the designs exactly; dark values mirror the dark scheme
// so the same screens stay readable in dark mode.
// ---------------------------------------------------------------------------

internal data class SnPalette(
    val bg: Color, val card: Color, val ink: Color, val muted: Color,
    val primary: Color, val deep: Color, val mint: Color, val border: Color,
    val divider: Color, val strongBorder: Color, val soft: Color,
    val segmented: Color, val trackOff: Color, val orange: Color,
    val onPrimary: Color, val unreadCard: Color, val readCard: Color
)

internal val SnLight = SnPalette(
    bg = Color(0xFFF4F8F7), card = Color.White, ink = Color(0xFF10211E),
    muted = Color(0xFF5B6B67), primary = Color(0xFF0F766E),
    deep = Color(0xFF0B4F4A), mint = Color(0xFFDDF1EE),
    border = Color(0xFFDDE7E4), divider = Color(0xFFE6EEEC),
    strongBorder = Color(0xFFC9D8D4), soft = Color(0xFFEEF3F2),
    segmented = Color(0xFFE3EEEB), trackOff = Color(0xFF9AA9A5),
    orange = Color(0xFFF59E0B), onPrimary = Color.White,
    unreadCard = Color.White, readCard = Color(0xFFF9FBFA)
)

internal val SnDark = SnPalette(
    bg = Color(0xFF0C1614), card = Color(0xFF14201E), ink = Color(0xFFE8F1EF),
    muted = Color(0xFF9DB1AC), primary = Color(0xFF14B8A6),
    deep = Color(0xFF7EE8D8), mint = Color(0xFF0F3B36),
    border = Color(0xFF25352F), divider = Color(0xFF25352F),
    strongBorder = Color(0xFF33565E), soft = Color(0xFF1B2A27),
    segmented = Color(0xFF1B2A27), trackOff = Color(0xFF4A5D58),
    orange = Color(0xFFFBBF24), onPrimary = Color(0xFF04211D),
    unreadCard = Color(0xFF14201E), readCard = Color(0xFF101A18)
)

@Composable
internal fun snPalette(): SnPalette =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) SnDark else SnLight

/** Screen ground: design bg, 16dp padding, column with [gap] spacing. */
@Composable
internal fun SnScreen(
    gap: Int = 14,
    bottomPadding: Int = 28,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val sn = snPalette()
    Column(
        Modifier.fillMaxSize().background(sn.bg)
            .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPadding.dp),
        verticalArrangement = Arrangement.spacedBy(gap.dp),
        content = content
    )
}

/** 44dp round back button + optional eyebrow (device) + 22/24sp title. */
@Composable
internal fun SnHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    eyebrow: String? = null,
    titleSize: Int = 22,
    trailing: @Composable (() -> Unit)? = null
) {
    val sn = snPalette()
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onBack != null) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(sn.card)
                    .border(1.dp, sn.border, CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back", tint = sn.ink,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Column(Modifier.weight(1f)) {
            if (eyebrow != null) {
                Text(eyebrow, color = sn.muted, fontSize = 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Text(title, color = sn.ink, fontSize = titleSize.sp,
                fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing()
    }
}

/** White design card: 1dp border, radius 24 (20/28 variants), no shadow. */
@Composable
internal fun SnCard(
    modifier: Modifier = Modifier,
    radius: Int = 24,
    padding: Int = 16,
    container: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val sn = snPalette()
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(radius.dp))
            .background(container ?: sn.card)
            .border(1.dp, sn.border, RoundedCornerShape(radius.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(padding.dp),
        content = content
    )
}

@Composable
internal fun SnPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Int = 52,
    radius: Int = 16,
    icon: ImageVector? = null
) {
    val sn = snPalette()
    Box(
        modifier.height(height.dp).clip(RoundedCornerShape(radius.dp))
            .background(if (enabled) sn.primary else sn.segmented)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null,
                    tint = if (enabled) sn.onPrimary else sn.muted,
                    modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = if (enabled) sn.onPrimary else sn.muted,
                fontSize = if (height >= 56) 17.sp else 16.sp,
                fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Mint / soft secondary button (design "New code", "Cancel", share). */
@Composable
internal fun SnMintButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Int = 52,
    soft: Boolean = false
) {
    val sn = snPalette()
    Box(
        modifier.height(height.dp).clip(RoundedCornerShape(16.dp))
            .background(if (soft) sn.soft else sn.mint)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) (if (soft) sn.ink else sn.deep) else sn.muted,
            fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

/** Design switch: 48x28 track (52x30 large), white 22/24dp thumb. */
@Composable
internal fun SnSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    large: Boolean = false
) {
    val sn = snPalette()
    val trackW = if (large) 52.dp else 48.dp
    val trackH = if (large) 30.dp else 28.dp
    val thumb = if (large) 24.dp else 22.dp
    Box(
        Modifier.size(trackW, trackH).clip(RoundedCornerShape(trackH / 2))
            .background(
                when {
                    !enabled -> sn.segmented
                    checked -> sn.primary
                    else -> sn.trackOff
                }
            )
            .toggleable(
                value = checked, enabled = enabled, role = Role.Switch
            ) { onCheckedChange(it) }
            .padding(horizontal = 3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.size(thumb).clip(CircleShape).background(Color.White))
    }
}

/** Design filter chip: 40dp pill, filled primary when selected. */
@Composable
internal fun SnChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val sn = snPalette()
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp))
            .background(if (selected) sn.primary else sn.card)
            .then(if (selected) Modifier else Modifier.border(1.dp, sn.border, RoundedCornerShape(20.dp)))
            .clickable { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (selected) sn.onPrimary else sn.ink,
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Design segmented control (Reports Week/Month, sheet tabs). */
@Composable
internal fun SnSegmented(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val sn = snPalette()
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(sn.segmented).padding(4.dp)
    ) {
        labels.forEachIndexed { index, label ->
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (index == selected) sn.card else Color.Transparent)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(label,
                    color = if (index == selected) sn.deep else sn.muted,
                    fontSize = 14.sp,
                    fontWeight = if (index == selected) FontWeight.Bold else FontWeight.SemiBold)
            }
        }
    }
}

/** Online/offline pill exactly as AppRules design (green) / muted offline. */
@Composable
internal fun SnOnlinePill(online: Boolean, connected: Boolean = true) {
    val sn = snPalette()
    val bg = when {
        online -> Color(0xFFDDF3E6)
        sn == SnDark -> sn.soft
        else -> Color(0xFFEEF3F2)
    }
    val fg = if (online) Color(0xFF166534) else sn.muted
    Row(
        Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(bg)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape)
            .background(if (online) Color(0xFF16A34A) else sn.trackOff))
        Text(
            when {
                online -> "Online"
                connected -> "Offline"
                else -> "No device"
            },
            color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold
        )
    }
}

/** No-device / empty card in design chrome. */
@Composable
internal fun SnEmptyCard(title: String, subtitle: String? = null) {
    val sn = snPalette()
    SnCard {
        Text(title, color = sn.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = sn.muted, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

/** Active paired device + display label ("Aarav's phone" eyebrow source). */
internal data class SnDevice(val device: PairedDevice?, val label: String, val childName: String)

@Composable
internal fun rememberSnDevice(viewModel: ParentViewModel): SnDevice {
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val childProfiles by viewModel.childProfiles.collectAsStateWithLifecycle()
    val paired = devices.filter { it.paired && !it.revoked }
    val device = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()
    val childName = device?.let { childProfiles[it.deviceId]?.first?.takeIf { n -> n.isNotBlank() } }
        ?: device?.deviceName?.takeIf { it.isNotBlank() } ?: ""
    val label = when {
        device == null -> "No device connected"
        childProfiles[device.deviceId]?.first?.isNotBlank() == true -> "$childName's phone"
        else -> device.deviceName.ifBlank { "Child device" }
    }
    return SnDevice(device, label, childName)
}

internal fun snClock12(hhmm: String): String {
    val parts = hhmm.trim().split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: return hhmm
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val suffix = if (hour < 12) "AM" else "PM"
    val h12 = when {
        hour % 12 == 0 -> 12
        else -> hour % 12
    }
    return String.format(Locale.US, "%d:%02d %s", h12, minute, suffix)
}

internal fun snDurationHm(minutes: Long): String =
    String.format(Locale.US, "%dh %02dm", minutes / 60, minutes % 60)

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
    "SOS" -> Icons.Rounded.WarningAmber
    "BATTERY" -> Icons.Rounded.ErrorOutline
    "LOCATION" -> Icons.Rounded.LocationOn
    "SCREEN_TIME" -> Icons.Rounded.AccessTime
    "SYNC" -> Icons.Rounded.Sync
    "SAFETY" -> Icons.Rounded.Shield
    else -> Icons.Rounded.Notifications
}

internal fun alertColor(type: String): Color = when (type) {
    "SOS" -> Color(0xFFB4233A)
    "SAFETY" -> Color(0xFF3730A3)
    "BATTERY" -> Color(0xFF8A5200)
    "LOCATION" -> Color(0xFFB4233A)
    "SCREEN_TIME" -> Color(0xFF0B4F4A)
    "SYNC" -> Color(0xFF166534)
    else -> Color(0xFF0B4F4A)
}

internal fun alertBg(type: String): Color = when (type) {
    "SOS", "LOCATION" -> Color(0xFFFDE4E7)
    "SAFETY" -> Color(0xFFE4E9FF)
    "BATTERY" -> Color(0xFFFFEFD1)
    "SYNC" -> Color(0xFFDDF3E6)
    else -> Color(0xFFDDF1EE)
}

@Composable
internal fun GPill(text: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(28.dp).clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 10.dp)
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            title, color = snPalette().ink, fontSize = 15.sp,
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
        Modifier.size(sizeDp.dp).clip(CircleShape)
            .background(Color(0xFFF59E0B))
            .border(3.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(initial, color = Color(0xFF3A2400), fontWeight = FontWeight.Bold,
            fontSize = 16.sp)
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
        colors = CardDefaults.cardColors(containerColor = snPalette().card),
        border = androidx.compose.foundation.BorderStroke(1.dp, snPalette().border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.size(40.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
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
            val barWidth = slot - 10.dp.toPx()
            values.forEachIndexed { index, value ->
                val barHeight = ((value.toFloat() / maxValue) * (size.height - 12f)).coerceAtLeast(4f)
                drawRoundRect(
                    color = if (value == (values.maxOrNull() ?: 0L) && value > 0) Color(0xFF0F766E) else Color(0xFFB9DCD7),
                    topLeft = Offset(index * slot + (slot - barWidth) / 2f, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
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
        val sn = snPalette()
        SnCard(radius = 20, padding = 14) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    statusMessage!!, Modifier.weight(1f), color = sn.muted,
                    fontSize = 13.sp, lineHeight = 19.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                TextButton(onClick = { viewModel.clearStatusMessage() }) {
                    Text("Dismiss", color = sn.deep, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Disconnected / offline empty state for remote screens. Returns true
 * only when a connected child device is online — command buttons use
 * that to stay disabled until then.
 */
@Composable
internal fun DeviceGateCard(
    viewModel: ParentViewModel,
    onPair: (() -> Unit)? = null
): Boolean {
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val online by viewModel.childOnline.collectAsStateWithLifecycle()
    if (connected && online) return true
    SnCard(radius = 20, padding = 14) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (connected) Icons.Rounded.WifiOff else Icons.Rounded.Devices,
                contentDescription = null,
                tint = GuardianColors.Warning,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                if (connected) "Device offline" else "No device connected",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            GPill(
                if (connected) "OFFLINE" else "NOT CONNECTED",
                GuardianColors.Warning
            )
        }
        if (!connected && onPair != null) {
            Spacer(Modifier.height(12.dp))
            SnPrimaryButton(
                text = "Pair a device",
                onClick = onPair,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    return false
}

/** Front / Back camera choice for photo and video requests. */
@Composable
internal fun CameraChoiceDialog(
    title: String,
    onDismiss: () -> Unit,
    onChoose: (String) -> Unit
) {
    AlertDialog(
        shape = RoundedCornerShape(28.dp),
        containerColor = snPalette().card,
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SnPrimaryButton(
                    text = "Back camera",
                    onClick = { onChoose("back") },
                    modifier = Modifier.fillMaxWidth()
                )
                SnMintButton(
                    text = "Front camera",
                    onClick = { onChoose("front") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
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
        shape = RoundedCornerShape(28.dp),
        containerColor = snPalette().card,
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SnMintButton(text = "From $start", onClick = { pickingStart = true },
                        modifier = Modifier.weight(1f))
                    SnMintButton(text = "To $end", onClick = { pickingStart = false },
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
            shape = RoundedCornerShape(28.dp),
            containerColor = snPalette().card,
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
    val sn = snPalette()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val online by viewModel.childOnline.collectAsStateWithLifecycle()
    val dev = rememberSnDevice(viewModel)
    val paused = connected && rules.ruleValue("internet_pause") == "on"
    val lastCommand = commands.firstOrNull { it.type == "INTERNET_PAUSE" }
    var confirmPause by remember { mutableStateOf<Boolean?>(null) }

    SnScreen {
        SnHeader("Internet", onBack = onBack, eyebrow = dev.label) {
            SnOnlinePill(online, connected)
        }
        StatusMessageCard(viewModel)
        if (!connected || !online) DeviceGateCard(viewModel)
        SnCard(radius = 28, padding = 20) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape)
                        .background(if (paused || !connected) Color(0xFFFFEFD1) else sn.mint),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (paused || !connected) Icons.Rounded.WifiOff else Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = if (paused || !connected) Color(0xFF8A5200) else sn.deep,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    if (!connected) "No device connected"
                    else if (paused) "Internet paused" else "Internet on",
                    color = sn.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold
                )
                Text(dev.label, color = sn.muted, fontSize = 13.sp)
                if (lastCommand != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Last request ${Format.relativeTime(lastCommand.createdAtMillis, System.currentTimeMillis())}",
                            color = sn.muted, fontSize = 13.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        GCommandPill(lastCommand.status)
                    }
                }
            }
        }
        SnPrimaryButton(
            text = if (paused) "Resume internet" else "Pause internet",
            onClick = { confirmPause = !paused },
            modifier = Modifier.fillMaxWidth(),
            enabled = online,
            icon = if (paused) Icons.Rounded.Wifi else Icons.Rounded.WifiOff
        )
        SnCard(radius = 20, padding = 0) {
            SnNavRow(Icons.Rounded.FilterAlt, Color(0xFFFDE4E7), Color(0xFFB4233A),
                "Website filter", "Categories and websites") { navigate(Routes.FILTER) }
            Box(Modifier.fillMaxWidth().height(1.dp).background(sn.divider))
            SnNavRow(Icons.Rounded.Router, sn.mint, sn.deep,
                "Remote commands", "History") { navigate(Routes.COMMANDS) }
        }
    }

    confirmPause?.let { pause ->
        ConfirmationDialog(
            title = if (pause) "Pause internet?" else "Resume internet?",
            message = if (pause) "Pause internet?" else "Resume internet?",
            confirmText = if (pause) "Pause" else "Resume",
            onConfirm = {
                viewModel.setInternetPause(pause)
                confirmPause = null
            },
            onDismiss = { confirmPause = null }
        )
    }
}

/** Design list row: 40dp tinted icon circle, title/sub, chevron. */
@Composable
internal fun SnNavRow(
    icon: ImageVector, bg: Color, fg: Color,
    title: String, subtitle: String, onClick: () -> Unit
) {
    val sn = snPalette()
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(bg),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = sn.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = sn.muted, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null,
            tint = sn.muted, modifier = Modifier.size(20.dp))
    }
}

// ----------------------------------------------------------------- Reports
// Design dc_26: header, Week/Month segmented, total + pill, 7 bars with
// value/day labels, "Where the time went" bars, mint share button.
// Real data only: usage comes from the existing usage flows (last 7 days),
// so Month aggregates the available days of this month and says so; the
// pill shows the real daily average (no last-week data exists to compare).

@Composable
fun ReportsScreen(
    viewModel: ParentViewModel,
    navigate: (String) -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val sn = snPalette()
    val context = LocalContext.current
    val weekUsage by viewModel.weekUsage.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val dev = rememberSnDevice(viewModel)
    var tab by remember { mutableStateOf(0) } // 0 Week, 1 Month

    LaunchedEffect(Unit) { viewModel.refreshUsage() }
    val report = viewModel.weeklyReport

    val monthStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val periodUsage = if (tab == 0) weekUsage
        else weekUsage.filter { it.dayStartMillis >= monthStart }
    val totalMinutes = periodUsage.sumOf { it.foregroundMillis } / 60000
    val byDay = periodUsage.groupBy { it.dayStartMillis }
        .mapValues { (_, entries) -> entries.sumOf { it.foregroundMillis } / 60000 }
        .toSortedMap()
    val maxDay = byDay.values.maxOrNull() ?: 0L
    val avgPerDay = if (byDay.isEmpty()) 0L else totalMinutes / byDay.size
    val byApp = periodUsage.groupBy { it.appLabel.ifBlank { it.packageName } }
        .mapValues { (_, entries) -> entries.sumOf { it.foregroundMillis } / 60000 }
        .entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(5)
    val catColors = listOf(
        Color(0xFF0F766E), Color(0xFF6366F1), Color(0xFFF59E0B),
        Color(0xFFE11D48), Color(0xFF7A8B86)
    )

    SnScreen {
        SnHeader("Reports", onBack = onBack, eyebrow = dev.label)
        StatusMessageCard(viewModel)
        if (!connected) SnEmptyCard("No device connected", "Pair a device to see reports.")
        SnSegmented(listOf("Week", "Month"), tab, { tab = it })

        SnCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        if (tab == 0) "Total this week" else "Total this month",
                        color = sn.muted, fontSize = 13.sp
                    )
                    Text(
                        if (periodUsage.isEmpty()) "—" else snDurationHm(totalMinutes),
                        color = sn.ink, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                        lineHeight = 33.sp
                    )
                }
                if (periodUsage.isNotEmpty()) {
                    Box(
                        Modifier.height(28.dp).clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFDDF3E6)).padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${snDurationHm(avgPerDay)} avg/day",
                            color = Color(0xFF166534), fontSize = 12.sp,
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (byDay.isEmpty()) {
                Text("No usage yet", color = sn.muted, fontSize = 14.sp)
            } else {
                Row(
                    Modifier.fillMaxWidth().height(120.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    byDay.entries.forEach { (day, minutes) ->
                        Column(
                            Modifier.weight(1f).height(120.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(
                                if (minutes > 0) snDurationHm(minutes) else "0m",
                                color = sn.muted, fontSize = 11.sp, maxLines = 1
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier.fillMaxWidth()
                                    .height(
                                        if (maxDay <= 0) 4.dp
                                        else (76f * minutes / maxDay).coerceAtLeast(4f).dp
                                    )
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (minutes == maxDay && minutes > 0) sn.primary
                                        else Color(0xFFB9DCD7)
                                    )
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                SimpleDateFormat("EEE", Locale.getDefault()).format(Date(day)),
                                color = sn.muted, fontSize = 11.sp, maxLines = 1
                            )
                        }
                    }
                }
            }
            if (tab == 1) {
                Spacer(Modifier.height(8.dp))
                Text("Based on the last 7 days synced.", color = sn.muted, fontSize = 12.sp)
            }
        }

        SnCard {
            Text("Where the time went", color = sn.ink, fontSize = 15.sp,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            if (byApp.isEmpty()) {
                Text("No usage yet", color = sn.muted, fontSize = 14.sp)
            } else {
                byApp.forEachIndexed { index, (label, minutes) ->
                    if (index > 0) Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, color = sn.ink, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(snDurationHm(minutes), color = sn.muted, fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier.fillMaxWidth().height(8.dp)
                            .clip(RoundedCornerShape(4.dp)).background(sn.segmented)
                    ) {
                        Box(
                            Modifier.fillMaxWidth(
                                if (totalMinutes <= 0) 0f
                                else (minutes.toFloat() / totalMinutes).coerceIn(0f, 1f)
                            ).height(8.dp).clip(RoundedCornerShape(4.dp))
                                .background(catColors[index % catColors.size])
                        )
                    }
                }
            }
        }

        SnCard(radius = 20, padding = 0) {
            SnNavRow(Icons.Rounded.History, sn.mint, sn.deep,
                "Activity log", "Alerts and requests") { navigate(Routes.ACTIVITY) }
            Box(Modifier.fillMaxWidth().height(1.dp).background(sn.divider))
            SnNavRow(Icons.Rounded.AccessTime, Color(0xFFE4E9FF), Color(0xFF3730A3),
                "Screen time", "Limit ${snDurationHm(report.limitMinutes.toLong())} · today ${snDurationHm(report.todayMinutes)}"
            ) { navigate(Routes.SCREEN_TIME) }
        }

        Spacer(Modifier.height(2.dp))
        SnMintButton(
            text = if (dev.childName.isNotBlank()) "Share report with ${dev.childName}"
                else "Share report",
            onClick = { viewModel.sendMessage(report.summaryText) },
            modifier = Modifier.fillMaxWidth(),
            enabled = connected
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Safenest weekly report")
                    putExtra(Intent.EXTRA_TEXT, report.summaryText)
                }
                try {
                    context.startActivity(Intent.createChooser(intent, "Share weekly report"))
                } catch (e: Exception) {
                    // No share target; report stays visible above.
                }
            }) {
                Text("Share summary…", color = sn.deep, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ------------------------------------------------------------ Notifications
// Design dc_11 (Alerts tab): 24sp title + sliders button, All/Important/
// Unread chips with real counts, TODAY/YESTERDAY groups, 20dp-radius rows
// with tinted icon circle, time and unread dot. The bottom nav is owned by
// ParentApp (add ALERTS there) — not duplicated here. Opening Alerts no
// longer auto-marks everything read, so Unread stays truthful; tapping a
// row marks it read, long-press deletes it.

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotificationsCenterScreen(
    viewModel: ParentViewModel,
    navigate: (String) -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val sn = snPalette()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(0) } // All / Important / Unread
    var menuOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SafetyAlert?>(null) }
    val visible = when (filter) {
        1 -> alerts.filter { isImportantAlert(it) }
        2 -> alerts.filter { !it.read }
        else -> alerts
    }
    val sorted = visible.sortedByDescending { it.createdAtMillis }
    val groups = sorted.groupBy { alertDayLabel(it.createdAtMillis) }

    SnScreen(gap = 14) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(sn.card)
                        .border(1.dp, sn.border, CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back", tint = sn.ink,
                        modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
            }
            Text("Alerts", color = sn.ink, fontSize = 24.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(sn.card)
                        .border(1.dp, sn.border, CircleShape)
                        .clickable { menuOpen = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Notification settings",
                        tint = sn.ink, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Notification settings") },
                        onClick = { menuOpen = false; navigate(Routes.SETTINGS) }
                    )
                    if (alerts.any { !it.read }) {
                        DropdownMenuItem(
                            text = { Text("Mark all read") },
                            onClick = { menuOpen = false; viewModel.markAllAlertsRead() }
                        )
                    }
                    if (alerts.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Clear all") },
                            onClick = { menuOpen = false; viewModel.clearAllAlerts() }
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SnChip("All ${alerts.size}", filter == 0) { filter = 0 }
            SnChip("Important ${alerts.count { isImportantAlert(it) }}", filter == 1) { filter = 1 }
            SnChip("Unread ${alerts.count { !it.read }}", filter == 2) { filter = 2 }
        }

        if (sorted.isEmpty()) {
            SnEmptyCard(
                when {
                    !connected && alerts.isEmpty() -> "No device connected"
                    filter == 1 -> "No important alerts"
                    filter == 2 -> "All caught up"
                    else -> "No alerts"
                },
                if (!connected && alerts.isEmpty()) "Pair a device to get alerts." else null
            )
        } else {
            groups.forEach { (label, items) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(label, color = sn.muted, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
                        modifier = Modifier.padding(start = 4.dp))
                    items.forEach { alert ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (alert.read) sn.readCard else sn.unreadCard)
                                .border(1.dp, sn.border, RoundedCornerShape(20.dp))
                                .combinedClickable(
                                    onClick = { viewModel.markAlertRead(alert.id) },
                                    onLongClick = { deleteTarget = alert }
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape)
                                    .background(alertBg(alert.type)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(alertIcon(alert.type), contentDescription = alert.type,
                                    tint = alertColor(alert.type),
                                    modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(alert.title, color = sn.ink, fontSize = 15.sp,
                                    fontWeight = if (alert.read) FontWeight.SemiBold
                                        else FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(alert.body, color = sn.muted, fontSize = 13.sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    SimpleDateFormat("h:mm a", Locale.getDefault())
                                        .format(Date(alert.createdAtMillis)),
                                    color = sn.muted, fontSize = 12.sp
                                )
                                Box(
                                    Modifier.size(10.dp).clip(CircleShape)
                                        .background(
                                            if (alert.read) Color.Transparent else sn.primary
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    deleteTarget?.let { alert ->
        ConfirmationDialog(
            title = "Delete alert?",
            message = alert.title,
            confirmText = "Delete",
            onConfirm = {
                viewModel.deleteAlert(alert.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}

private fun alertDayLabel(millis: Long): String {
    val cal = Calendar.getInstance()
    val todayStart = cal.apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return when {
        millis >= todayStart -> "TODAY"
        millis >= todayStart - 24L * 60 * 60 * 1000 -> "YESTERDAY"
        else -> SimpleDateFormat("d MMM yyyy", Locale.getDefault())
            .format(Date(millis)).uppercase(Locale.getDefault())
    }
}

// ---------------------------------------------------------- Location safety
// Design dc_27 (Safe zones): header, 260dp stylised map with dashed zone
// circles + orange child marker, "at Home · updated" line, zone rows with
// switches, primary Add button, transparency footer. Map geometry is
// projected from the real zone/location coordinates; switches toggle the
// zone's arrival+departure alerts together (both are real rule flags).

@Composable
fun LocationSafetyScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val sn = snPalette()
    val context = LocalContext.current
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val online by viewModel.childOnline.collectAsStateWithLifecycle()
    val latest by viewModel.latestLocation.collectAsStateWithLifecycle()
    val history by viewModel.recentLocations.collectAsStateWithLifecycle()
    val retention by viewModel.locationRetentionDays.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val dev = rememberSnDevice(viewModel)
    val zones = if (connected) parseSafeZones(rules.ruleValue("geofence_zones")) else emptyList()
    var showAddZone by remember { mutableStateOf(false) }
    var zoneToRemove by remember { mutableStateOf<SafeZone?>(null) }

    val insideZone = latest?.let { loc ->
        zones.firstOrNull { zone ->
            snDistanceMeters(loc.latitude, loc.longitude, zone.latitude, zone.longitude) <=
                zone.radiusMeters
        }
    }

    SnScreen(gap = 14) {
        SnHeader("Safe zones", onBack = onBack, eyebrow = dev.label)
        StatusMessageCard(viewModel)
        if (!connected) {
            SnEmptyCard("No device connected", "Pair a device to see location and safe zones.")
        }

        SafeZoneMap(zones = zones, latest = if (connected) latest else null,
            childInitial = dev.childName.trim().firstOrNull()?.uppercase() ?: "•")

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                when {
                    !connected -> "No device connected"
                    latest == null -> "No location yet"
                    insideZone != null ->
                        "${dev.childName.ifBlank { "Your child" }} is at ${insideZone.name}"
                    else -> "Not in a safe zone"
                },
                color = sn.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f), maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                latest?.let {
                    "Updated ${Format.relativeTime(it.recordedAtMillis, System.currentTimeMillis())}"
                } ?: "",
                color = sn.muted, fontSize = 14.sp
            )
        }

        if (zones.isEmpty()) {
            SnEmptyCard("No safe zones", "Add Home or School to get arrival alerts.")
        } else {
            SnCard(padding = 0) {
                zones.forEachIndexed { index, zone ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                            .height(1.dp).background(sn.divider))
                    }
                    val palette = snZonePalette(index)
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            openMaps(context, zone.latitude, zone.longitude, zone.name)
                        }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(palette.first),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Place, contentDescription = null,
                                tint = palette.second, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(zone.name, color = sn.ink, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(
                                "${zone.radiusMeters} m radius · " + when {
                                    zone.arrivalAlert && zone.departureAlert ->
                                        "Alert on arrival and leaving"
                                    zone.arrivalAlert -> "Alert on arrival"
                                    zone.departureAlert -> "Alert when leaving"
                                    else -> "Alerts off"
                                },
                                color = sn.muted, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        SnSwitch(
                            checked = zone.arrivalAlert || zone.departureAlert,
                            enabled = connected,
                            onCheckedChange = { on ->
                                viewModel.addSafeZone(zone.name, zone.latitude,
                                    zone.longitude, zone.radiusMeters, on, on)
                            }
                        )
                        IconButton(onClick = { zoneToRemove = zone }) {
                            Icon(Icons.Rounded.Delete,
                                contentDescription = "Remove ${zone.name}",
                                tint = sn.muted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        SnPrimaryButton(
            text = "+ Add safe zone",
            onClick = { showAddZone = true },
            modifier = Modifier.fillMaxWidth(),
            enabled = connected
        )
        Text(
            "${dev.childName.ifBlank { "Your child" }} sees that location is shared and which zones you set.",
            color = sn.muted, fontSize = 12.sp, lineHeight = 18.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SnPrimaryButton(
                text = "Update location",
                onClick = { viewModel.sendCommand("REQUEST_LOCATION", "location") },
                modifier = Modifier.weight(1f), enabled = online
            )
            SnMintButton(
                text = "Open in Maps",
                onClick = {
                    latest?.let { openMaps(context, it.latitude, it.longitude, "Safenest") }
                },
                modifier = Modifier.weight(1f), enabled = latest != null
            )
        }
        if (latest != null && connected) {
            Text(
                String.format(Locale.US, "%.5f, %.5f", latest!!.latitude, latest!!.longitude) +
                    " · ±${latest!!.accuracyMeters.toInt()} m",
                color = sn.muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SnCard(radius = 20) {
            Text("History retention: $retention days", color = sn.ink,
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Slider(
                value = retention.toFloat(),
                onValueChange = { viewModel.setLocationRetention(it.toInt().coerceIn(1, 90)) },
                valueRange = 1f..90f, steps = 88,
                colors = SliderDefaults.colors(
                    thumbColor = sn.primary, activeTrackColor = sn.primary,
                    inactiveTrackColor = sn.segmented
                )
            )
        }

        GSectionHeader("Location history")
        if (history.isEmpty() || !connected) {
            Text("No locations", color = sn.muted, fontSize = 14.sp)
        } else {
            val byDay = history.groupBy {
                SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault())
                    .format(Date(it.recordedAtMillis))
            }
            byDay.forEach { (day, records) ->
                Text(day, color = sn.deep, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                records.forEach { record ->
                    LocationHistoryRow(record) {
                        openMaps(context, record.latitude, record.longitude, "Safenest")
                    }
                }
            }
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
            message = "Remove \"${zone.name}\"?",
            confirmText = "Remove",
            onConfirm = {
                viewModel.removeSafeZone(zone.name)
                zoneToRemove = null
            },
            onDismiss = { zoneToRemove = null }
        )
    }
}

private fun snZonePalette(index: Int): Pair<Color, Color> = when (index % 3) {
    0 -> Color(0xFFDDF1EE) to Color(0xFF0B4F4A)
    1 -> Color(0xFFE4E9FF) to Color(0xFF3730A3)
    else -> Color(0xFFFFEFD1) to Color(0xFF8A5200)
}

private fun snDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val earth = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
        kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
        kotlin.math.sin(dLng / 2) * kotlin.math.sin(dLng / 2)
    return 2 * earth * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
}

/** Stylised design map; zone/child positions projected from real coords. */
@Composable
private fun SafeZoneMap(zones: List<SafeZone>, latest: LocationRecord?, childInitial: String) {
    val sn = snPalette()
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp))
            .background(Color(0xFFDCEBE7))
            .border(1.dp, sn.border, RoundedCornerShape(24.dp))
    ) {
        val w = maxWidth.value
        val h = 260f
        Canvas(Modifier.fillMaxSize()) {
            // Roads and park blocks (design backdrop).
            drawRect(Color(0xFFC5E3D3), Offset(size.width * 0.64f, 18.dp.toPx()),
                Size(90.dp.toPx(), 70.dp.toPx()))
            drawRect(Color(0xFFCFE0DB), Offset(40.dp.toPx(), 180.dp.toPx()),
                Size(100.dp.toPx(), 60.dp.toPx()))
            drawLine(Color.White, Offset(-40.dp.toPx(), 110.dp.toPx()),
                Offset(size.width + 40.dp.toPx(), 30.dp.toPx()), 16.dp.toPx())
            drawRect(Color.White, Offset(0f, 150.dp.toPx()),
                Size(size.width, 22.dp.toPx()))
            drawRect(Color.White, Offset(210.dp.toPx(), 0f),
                Size(22.dp.toPx(), size.height))
        }
        // Project real coordinates into the box (equirectangular, padded).
        val points = zones.map { it.latitude to it.longitude } +
            listOfNotNull(latest?.let { it.latitude to it.longitude })
        fun project(lat: Double, lng: Double): Pair<Float, Float> {
            if (points.isEmpty()) return 0.5f to 0.5f
            val minLat = points.minOf { it.first }; val maxLat = points.maxOf { it.first }
            val minLng = points.minOf { it.second }; val maxLng = points.maxOf { it.second }
            val latSpan = (maxLat - minLat).takeIf { it > 0.0005 } ?: 0.004
            val lngSpan = (maxLng - minLng).takeIf { it > 0.0005 } ?: 0.004
            val x = 0.18f + 0.64f * ((lng - minLng) / lngSpan).toFloat()
            val y = 0.82f - 0.64f * ((lat - minLat) / latSpan).toFloat()
            return x.coerceIn(0.08f, 0.92f) to y.coerceIn(0.10f, 0.90f)
        }
        zones.forEachIndexed { index, zone ->
            val (fx, fy) = project(zone.latitude, zone.longitude)
            val diameter = (zone.radiusMeters / 2.2f).coerceIn(64f, 140f)
            val palette = snZonePalette(index)
            Box(
                Modifier.offset(
                    x = (w * fx - diameter / 2).dp, y = (h * fy - diameter / 2).dp
                ).size(diameter.dp)
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(palette.second.copy(alpha = 0.16f))
                    drawCircle(
                        palette.second, style = Stroke(
                            2.dp.toPx(),
                            pathEffect = androidx.compose.ui.graphics.PathEffect
                                .dashPathEffect(floatArrayOf(10f, 8f))
                        )
                    )
                }
            }
            Box(
                Modifier.offset(x = (w * fx - 10).dp, y = (h * fy - 10).dp)
                    .size(20.dp).clip(CircleShape).background(palette.second)
                    .border(3.dp, Color.White, CircleShape)
            )
            Box(
                Modifier.offset(x = (w * fx - 28).dp, y = (h * fy - diameter / 2 + 12).dp)
                    .height(24.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(zone.name, color = SnLight.ink, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        if (latest != null) {
            val (fx, fy) = project(latest.latitude, latest.longitude)
            Box(
                Modifier.offset(x = (w * fx + 6).dp, y = (h * fy + 4).dp)
                    .size(34.dp).clip(CircleShape).background(Color(0xFFF59E0B))
                    .border(3.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(childInitial, color = Color(0xFF3A2400), fontSize = 14.sp,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LocationHistoryRow(record: LocationRecord, onOpenMaps: () -> Unit) {
    val sn = snPalette()
    SnCard(radius = 20, padding = 14, onClick = onOpenMaps) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color(0xFFFDE4E7)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Place, contentDescription = null,
                    tint = Color(0xFFB4233A), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    String.format(Locale.US, "%.5f, %.5f", record.latitude, record.longitude),
                    color = sn.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                )
                Text(
                    "±${record.accuracyMeters.toInt()} m · " +
                        SimpleDateFormat("h:mm a", Locale.getDefault())
                            .format(Date(record.recordedAtMillis)) + " · " +
                        Format.relativeTime(record.recordedAtMillis, System.currentTimeMillis()),
                    color = sn.muted, fontSize = 13.sp
                )
            }
            Icon(Icons.Rounded.Map, contentDescription = "Open in Maps",
                tint = sn.muted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun AddSafeZoneDialog(
    latest: LocationRecord?,
    onDismiss: () -> Unit,
    onSave: (String, Double, Double, Int, Boolean, Boolean) -> Unit
) {
    val sn = snPalette()
    var name by remember { mutableStateOf("") }
    var latText by remember { mutableStateOf(latest?.latitude?.toString() ?: "") }
    var lngText by remember { mutableStateOf(latest?.longitude?.toString() ?: "") }
    var radius by remember { mutableStateOf(200f) }
    var arrival by remember { mutableStateOf(true) }
    var departure by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        shape = RoundedCornerShape(28.dp),
        containerColor = sn.card,
        onDismissRequest = onDismiss,
        title = { Text("Add safe zone", color = sn.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    shape = RoundedCornerShape(14.dp),
                    value = name, onValueChange = { name = it },
                    label = { Text("Name (e.g. Home, School)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                if (latest != null) {
                    SnMintButton(
                        text = "Use last location",
                        onClick = {
                            latText = latest.latitude.toString()
                            lngText = latest.longitude.toString()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text("No location yet", color = sn.muted, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        shape = RoundedCornerShape(14.dp),
                        value = latText, onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f), singleLine = true
                    )
                    OutlinedTextField(
                        shape = RoundedCornerShape(14.dp),
                        value = lngText, onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f), singleLine = true
                    )
                }
                Text("Radius: ${radius.toInt()} m", color = sn.ink,
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Slider(
                    value = radius, onValueChange = { radius = it },
                    valueRange = 50f..2000f, steps = 38,
                    colors = SliderDefaults.colors(
                        thumbColor = sn.primary, activeTrackColor = sn.primary,
                        inactiveTrackColor = sn.segmented
                    )
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Arrival alert", color = sn.ink, fontSize = 15.sp,
                        modifier = Modifier.weight(1f))
                    SnSwitch(checked = arrival, onCheckedChange = { arrival = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Departure alert", color = sn.ink, fontSize = 15.sp,
                        modifier = Modifier.weight(1f))
                    SnSwitch(checked = departure, onCheckedChange = { departure = it })
                }
                if (error != null) Text(error!!, color = Color(0xFFB4233A), fontSize = 13.sp)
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
            }) { Text("Save zone", color = sn.deep, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = sn.muted) }
        }
    )
}

// ------------------------------------------------------------------ Rewards

@Composable
fun RewardsScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val points = rules.ruleValue("reward_points").toIntOrNull() ?: 0
    val redeemMinutes = rules.ruleValue("reward_redeem").toIntOrNull() ?: 0
    val extraMinutes = rules.ruleValue("extra_minutes").toIntOrNull() ?: 0
    var showCustom by remember { mutableStateOf(false) }
    var confirmApprove by remember { mutableStateOf(false) }

    val sn = snPalette()
    val dev = rememberSnDevice(viewModel)
    SnScreen {
            SnHeader("Rewards", onBack = onBack, eyebrow = dev.label)
            StatusMessageCard(viewModel)
            if (!connected) SnEmptyCard("No device connected", "Pair a device to award points.")
            SnCard {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                ) {
                    Box(
                        Modifier.size(84.dp).background(
                            Color(0xFFFFEFD1), CircleShape
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null,
                            tint = Color(0xFF8A5200), modifier = Modifier.size(42.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(if (connected) "$points" else "—", color = sn.ink, fontSize = 40.sp,
                        fontWeight = FontWeight.Bold)
                    Text("reward points", color = sn.muted)
                    if (extraMinutes > 0) {
                        Spacer(Modifier.height(8.dp))
                        GPill("+$extraMinutes EXTRA MINUTES GRANTED", GuardianColors.Success)
                    }
                }
            }

            if (redeemMinutes > 0) {
                SnCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CardGiftcard, contentDescription = null,
                            tint = Color(0xFFB4233A))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Redeem request", fontWeight = FontWeight.Bold)
                            Text(
                                "+$redeemMinutes minutes",
                                color = sn.muted
                            )
                        }
                        GPill("PENDING", GuardianColors.Warning)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SnPrimaryButton(
                            text = "Approve +$redeemMinutes min",
                            onClick = { confirmApprove = true },
                            modifier = Modifier.weight(1f),
                            enabled = connected
                        )
                        SnMintButton(
                            text = "Decline",
                            onClick = { viewModel.rejectRedeem() },
                            modifier = Modifier.weight(1f),
                            enabled = connected
                        )
                    }
                }
            }

            GSectionHeader("Award points")
            SnCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SnPrimaryButton(
                        text = "+10 points",
                        onClick = { viewModel.awardPoints(10) },
                        modifier = Modifier.weight(1f),
                        enabled = connected
                    )
                    SnPrimaryButton(
                        text = "+20 points",
                        onClick = { viewModel.awardPoints(20) },
                        modifier = Modifier.weight(1f),
                        enabled = connected
                    )
                }
                Spacer(Modifier.height(10.dp))
                SnMintButton(
                    text = "Custom amount",
                    onClick = { showCustom = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
    }

    if (showCustom) {
        var amountText by remember { mutableStateOf("") }
        AlertDialog(
            shape = RoundedCornerShape(28.dp),
            containerColor = sn.card,
            onDismissRequest = { showCustom = false },
            title = { Text("Award custom points", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    shape = RoundedCornerShape(14.dp),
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
            message = "+$redeemMinutes minutes?",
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
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val configured = connected && (selected.isNotEmpty() || domains.isNotEmpty())

    val sn = snPalette()
    val dev = rememberSnDevice(viewModel)
    SnScreen {
            SnHeader("Website filter", onBack = onBack, eyebrow = dev.label)
            StatusMessageCard(viewModel)
            if (!connected) SnEmptyCard("No device connected", "Pair a device to set the filter.")
            SnCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).background(
                            Color(0xFFFDE4E7), RoundedCornerShape(14.dp)
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.VpnLock, contentDescription = null,
                            tint = Color(0xFFB4233A), modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Filter status", fontWeight = FontWeight.Bold)
                        Text(
                            if (!connected) "Unknown"
                            else "${selected.size} categories • ${domains.size} sites",
                            color = sn.muted
                        )
                    }
                    GPill(
                        if (!connected) "UNKNOWN" else if (configured) "ON" else "OFF",
                        if (!connected) sn.muted
                        else if (configured) GuardianColors.Success else GuardianColors.Warning
                    )
                }
            }

            GSectionHeader("Block categories")
            SnCard {
                filterCategories.forEach { (key, label) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Public, contentDescription = null,
                            tint = sn.muted,
                            modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        SnSwitch(
                            checked = connected && key in selected,
                            enabled = connected,
                            onCheckedChange = { on ->
                                val updated = if (on) selected + key else selected - key
                                viewModel.setFilter(updated.toList(), domains)
                            }
                        )
                    }
                }
            }

            GSectionHeader("Blocked websites")
            SnCard {
                if (domains.isEmpty()) {
                    Text("No blocked websites",
                        color = sn.muted)
                    Spacer(Modifier.height(10.dp))
                } else {
                    domains.forEach { domain ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Block, contentDescription = null,
                                tint = Color(0xFFB4233A), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(domain, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            IconButton(onClick = {
                                viewModel.setFilter(selected.toList(), domains - domain)
                            }) {
                                Icon(Icons.Rounded.Delete,
                                    contentDescription = "Unblock $domain",
                                    tint = Color(0xFFB4233A))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedTextField(
                    shape = RoundedCornerShape(14.dp),
                    value = newDomain,
                    onValueChange = { newDomain = it; domainError = null },
                    label = { Text("Website (e.g. example.com)") },
                    leadingIcon = { Icon(Icons.Rounded.Language, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                if (domainError != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(domainError!!, color = Color(0xFFB4233A))
                }
                Spacer(Modifier.height(10.dp))
                SnPrimaryButton(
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
                    modifier = Modifier.fillMaxWidth()
                )
            }
    }
}
