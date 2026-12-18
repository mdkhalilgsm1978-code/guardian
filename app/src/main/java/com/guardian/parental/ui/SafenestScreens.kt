package com.guardian.parental.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.PairedDevice
import com.guardian.core.logic.Format
import com.guardian.parental.viewmodel.ParentViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/*
 * Safenest design screens (dc designs, 390x844, Inter scale):
 * Children, Activity log, Edit profile, App update, first-run HomeEmpty,
 * and the design bottom sheets (Ask / Sign out / Unpair). Shared chrome
 * (SnPalette, SnScreen, SnCard, buttons, chips, switch) lives in
 * PremiumScreens.kt; the Sf* helpers below are the extra design pieces
 * these screens need. Real data only — empty states stay honest.
 */

// ------------------------------------------------------------- Sf helpers

internal fun sfDark(sn: SnPalette): Boolean = sn == SnDark

internal fun sfGreenBg(sn: SnPalette) = if (sfDark(sn)) Color(0xFF123B26) else Color(0xFFDDF3E6)
internal fun sfGreenFg(sn: SnPalette) = if (sfDark(sn)) Color(0xFF6EE7A0) else Color(0xFF166534)
internal fun sfGreenDot(sn: SnPalette) = if (sfDark(sn)) Color(0xFF4ADE80) else Color(0xFF16A34A)
internal fun sfAmberBg(sn: SnPalette) = if (sfDark(sn)) Color(0xFF3D2E0B) else Color(0xFFFFEFD1)
internal fun sfAmberFg(sn: SnPalette) = if (sfDark(sn)) Color(0xFFFBBF24) else Color(0xFF7A4A00)
internal fun sfRoseBg(sn: SnPalette) = if (sfDark(sn)) Color(0xFF3F1620) else Color(0xFFFDE4E7)
internal fun sfRoseFg(sn: SnPalette) = if (sfDark(sn)) Color(0xFFFCA5B3) else Color(0xFFB4233A)
internal fun sfGreyBg(sn: SnPalette) = if (sfDark(sn)) Color(0xFF25352F) else Color(0xFFE6ECEA)
internal fun sfGreyFg(sn: SnPalette) = if (sfDark(sn)) Color(0xFF9DB1AC) else Color(0xFF3F4F4B)

/** Design tile icon colours (light, dark) by key. */
internal fun sfTileColors(sn: SnPalette, key: String): Pair<Color, Color> {
    val light = when (key) {
        "internet" -> Color(0xFFDDF3E6) to Color(0xFF166534)
        "apps" -> Color(0xFFE4E9FF) to Color(0xFF3730A3)
        "location" -> Color(0xFFFDE4E7) to Color(0xFFB4233A)
        "bedtime" -> Color(0xFFEDE7FF) to Color(0xFF5B21B6)
        "reports" -> Color(0xFFFFEFD1) to Color(0xFF8A5200)
        else -> Color(0xFFDDF1EE) to Color(0xFF0B4F4A)
    }
    if (!sfDark(sn)) return light
    return when (key) {
        "internet" -> Color(0xFF123B26) to Color(0xFF6EE7A0)
        "apps" -> Color(0xFF23275A) to Color(0xFFA5B4FC)
        "location" -> Color(0xFF3F1620) to Color(0xFFFCA5B3)
        "bedtime" -> Color(0xFF2E1F5C) to Color(0xFFC4B5FD)
        "reports" -> Color(0xFF3D2E0B) to Color(0xFFFBBF24)
        else -> Color(0xFF0F3B36) to Color(0xFF7EE8D8)
    }
}

/** Child avatar colours cycle as in Devices/Children designs. */
internal fun sfAvatarColors(sn: SnPalette, index: Int): Pair<Color, Color> {
    val keys = listOf("screen", "apps", "location", "reports", "bedtime", "internet")
    return sfTileColors(sn, keys[((index % keys.size) + keys.size) % keys.size])
}

/** Design pill: 28dp, radius 14, 12sp bold, optional 8dp dot. */
@Composable
internal fun SfPill(
    text: String,
    bg: Color,
    fg: Color,
    dot: Color? = null,
    height: Int = 28
) {
    Row(
        Modifier.height(height.dp).clip(RoundedCornerShape((height / 2).dp))
            .background(bg).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (dot != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        }
        Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Online / Offline / Revoked pill (Main + Devices designs). */
@Composable
internal fun SfStatusPill(device: PairedDevice) {
    val sn = snPalette()
    when {
        device.revoked -> SfPill("Revoked", sfRoseBg(sn), sfRoseFg(sn), sfRoseFg(sn))
        isDeviceOnline(device) ->
            SfPill("Online", sfGreenBg(sn), sfGreenFg(sn), sfGreenDot(sn))
        else -> SfPill(
            "Offline", sfGreyBg(sn),
            if (sfDark(sn)) sfGreyFg(sn) else Color(0xFF4B5B57),
            if (sfDark(sn)) sfGreyFg(sn) else Color(0xFF7A8B86)
        )
    }
}

/** Soft info chip (Devices/Children designs): 28dp, #EEF3F2, 12sp semibold. */
@Composable
internal fun SfInfoChip(text: String) {
    val sn = snPalette()
    Box(
        Modifier.height(28.dp).clip(RoundedCornerShape(14.dp))
            .background(sn.soft).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = sn.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Round avatar: real photo when set, solid design colour + initial otherwise. */
@Composable
internal fun SfAvatar(
    name: String?,
    photoBase64: String?,
    size: Int,
    bg: Color,
    fg: Color,
    fontSize: Int = 18
) {
    if (!photoBase64.isNullOrBlank()) {
        ProfileAvatar(name, photoBase64, sizeDp = size)
    } else {
        Box(
            Modifier.size(size.dp).clip(CircleShape).background(bg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                name?.trim()?.firstOrNull()?.uppercase() ?: "P",
                color = fg, fontSize = fontSize.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun SfSectionTitle(text: String) {
    val sn = snPalette()
    Text(text, color = sn.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
}

@Composable
internal fun SfDivider() {
    val sn = snPalette()
    Box(Modifier.fillMaxWidth().height(1.dp).background(sn.divider))
}

/** Status message (real flow feedback) in design chrome, dismissible. */
@Composable
internal fun SfStatusMessage(viewModel: ParentViewModel) {
    val sn = snPalette()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val message = statusMessage ?: return
    SnCard(padding = 14) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                message, Modifier.weight(1f), color = sn.ink, fontSize = 14.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "Dismiss", color = sn.deep, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { viewModel.clearStatusMessage() }
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            )
        }
    }
}

/** In-app update banner (only when a newer release really exists). */
@Composable
internal fun SfUpdateBanner(viewModel: ParentViewModel, onOpenUpdate: () -> Unit) {
    val sn = snPalette()
    val context = LocalContext.current
    val available by viewModel.updateAvailable.collectAsStateWithLifecycle()
    val info by viewModel.updateInfo.collectAsStateWithLifecycle()
    if (!available || info == null) return
    SnCard(container = sn.mint, onClick = onOpenUpdate) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.SystemUpdate, contentDescription = null,
                tint = sn.deep, modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Safenest ${info!!.tag} is available", color = sn.deep,
                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    "You have v${viewModel.appVersionName}", color = sn.deep,
                    fontSize = 13.sp
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SnPrimaryButton(
                "Download update", { openUpdateDownload(context, viewModel) },
                Modifier.weight(1f), height = 44
            )
            SnMintButton(
                "Later", { viewModel.dismissUpdateBanner() },
                Modifier.weight(1f), height = 44, soft = true
            )
        }
    }
}

/** Dashed add card (Devices/Children designs): 2dp dashed #A9CFCA, radius 24. */
@Composable
internal fun SfDashedCard(
    onClick: () -> Unit,
    padding: Int = 20,
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable { onClick() }
            .padding(padding.dp),
        horizontalAlignment = horizontalAlignment,
        content = content
    )
}

/** Wrapper that paints the dashed outline around [content]. */
@Composable
internal fun SfDashedBorder(content: @Composable () -> Unit) {
    val sn = snPalette()
    val dash = if (sfDark(sn)) Color(0xFF2E5A53) else Color(0xFFA9CFCA)
    Box {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 2.dp.toPx()
            drawRoundRect(
                color = dash,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(24.dp.toPx()),
                style = Stroke(
                    width = stroke,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f))
                )
            )
        }
        content()
    }
}

/** Centred empty state (SharedEmpty design). */
@Composable
internal fun SfEmpty(
    icon: ImageVector,
    title: String,
    body: String,
    buttonText: String? = null,
    onButton: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val sn = snPalette()
    Column(
        modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(sn.mint),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = sn.deep, modifier = Modifier.size(40.dp))
        }
        Text(
            title, color = sn.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            body, color = sn.muted, fontSize = 15.sp, lineHeight = 22.sp,
            textAlign = TextAlign.Center
        )
        if (buttonText != null && onButton != null) {
            Spacer(Modifier.height(2.dp))
            SnPrimaryButton(buttonText, onButton, Modifier.padding(horizontal = 4.dp))
        }
    }
}

/** Profile group (Profile design): 13sp label + white radius-24 row card. */
@Composable
internal fun SfGroup(
    title: String,
    danger: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val sn = snPalette()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            color = if (danger) sfRoseFg(sn) else sn.muted,
            fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp,
            modifier = Modifier.padding(start = 4.dp)
        )
        SnCard(padding = 0) {
            Column(Modifier.padding(horizontal = 16.dp), content = content)
        }
    }
}

/** Profile row: 36dp radius-12 icon tile, 15sp label, 13sp value, chevron. */
@Composable
internal fun SfRow(
    icon: ImageVector,
    label: String,
    value: String = "",
    danger: Boolean = false,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val sn = snPalette()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp))
                .background(if (danger) sfRoseBg(sn) else sn.mint),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, contentDescription = null,
                tint = if (danger) sfRoseFg(sn) else sn.deep,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            label, Modifier.weight(1f),
            color = if (danger) sfRoseFg(sn) else sn.ink,
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (value.isNotBlank()) {
            Text(
                value, color = sn.muted, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) trailing()
        if (showChevron) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null, tint = sn.muted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** Design text field: 13sp label, 56dp white radius-16 box, primary focus border. */
@Composable
internal fun SfField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    helper: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false
) {
    val sn = snPalette()
    var focused by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = sn.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Box(
            Modifier.fillMaxWidth().height(56.dp)
                .clip(RoundedCornerShape(16.dp)).background(sn.card)
                .border(
                    if (focused) 2.dp else 1.dp,
                    if (focused) sn.primary else sn.strongBorder,
                    RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty() && placeholder.isNotBlank()) {
                Text(placeholder, color = sn.muted, fontSize = 16.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = sn.ink, fontSize = 16.sp),
                cursorBrush = SolidColor(sn.primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                visualTransformation = if (password) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                modifier = Modifier.fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
            )
        }
        if (helper != null) {
            Text(helper, color = sn.muted, fontSize = 12.sp)
        }
    }
}

/** Design bottom sheet shell: radius 28 top, 40x5 handle, icon, centred title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SfSheet(
    icon: ImageVector,
    iconBg: Color,
    iconFg: Color,
    title: String,
    body: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val sn = snPalette()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = sn.card,
        dragHandle = {
            Box(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(40.dp, 5.dp).clip(RoundedCornerShape(3.dp))
                        .background(sn.strongBorder)
                )
            }
        }
    ) {
        Column(
            Modifier.fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconFg, modifier = Modifier.size(28.dp))
            }
            Text(
                title, color = sn.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (body != null) {
                Text(
                    body, color = sn.muted, fontSize = 15.sp, lineHeight = 22.sp,
                    textAlign = TextAlign.Center
                )
            }
            content()
        }
    }
}

/** "just now" / "5 min ago" / "2 h ago" / "3 d ago" (design wording). */
internal fun sfRelative(millis: Long): String {
    if (millis <= 0L) return "never"
    val seconds = ((System.currentTimeMillis() - millis) / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> "just now"
        seconds < 3600 -> "${seconds / 60} min ago"
        seconds < 86_400 -> "${seconds / 3600} h ago"
        else -> "${seconds / 86_400} d ago"
    }
}

/** "Today · 4:10 PM" / "Yesterday · 6:20 PM" / "Mon · 7:45 PM". */
internal fun sfDayTime(millis: Long): String {
    if (millis <= 0L) return "Unknown time"
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
    val cal = Calendar.getInstance()
    val todayStart = cal.apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val dayMs = 86_400_000L
    return when {
        millis >= todayStart -> "Today · $time"
        millis >= todayStart - dayMs -> "Yesterday · $time"
        millis >= todayStart - 6 * dayMs ->
            SimpleDateFormat("EEE", Locale.getDefault()).format(Date(millis)) + " · $time"
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(millis)) +
            " · $time"
    }
}

/** "21:30" -> "9:30pm", "22:00" -> "10pm" (compact tile wording). */
internal fun sfClockCompact(hhmm: String): String {
    val parts = hhmm.trim().split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: return hhmm
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val suffix = if (hour < 12) "am" else "pm"
    val h12 = if (hour % 12 == 0) 12 else hour % 12
    return if (minute == 0) "$h12$suffix"
    else String.format(Locale.US, "%d:%02d%s", h12, minute, suffix)
}

internal fun sfChildName(
    device: PairedDevice,
    profiles: Map<String, Pair<String, String>>
): String = profiles[device.deviceId]?.first?.takeIf { it.isNotBlank() }
    ?: device.deviceName.ifBlank { "Child device" }

/** Possessive device label when a child name is known: "Aarav's phone". */
internal fun sfDeviceLabel(
    device: PairedDevice,
    profiles: Map<String, Pair<String, String>>
): String {
    val child = profiles[device.deviceId]?.first?.takeIf { it.isNotBlank() }
    return if (child != null) "$child's phone"
    else device.deviceName.ifBlank { "Child device" }
}

// ---------------------------------------------------------------- Children

/** Children = the paired child devices, with their synced child profile. */
@Composable
fun ChildrenScreen(viewModel: ParentViewModel, onBack: () -> Unit, navigate: (String) -> Unit) {
    val sn = snPalette()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val childProfiles by viewModel.childProfiles.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val bedtime by viewModel.bedtime.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val blockedCount = parseAppBlocks(rules.ruleValue("app_block")).size
    var showInviteInfo by remember { mutableStateOf(false) }

    SnScreen(gap = 14, bottomPadding = 28) {
        SnHeader(title = "Children", onBack = onBack)
        SfStatusMessage(viewModel)
        if (devices.isEmpty()) {
            SfEmpty(
                icon = Icons.Rounded.People,
                title = "No children yet",
                body = "Pair a child device and it will show up here.",
                modifier = Modifier.padding(vertical = 24.dp)
            )
        }
        devices.forEachIndexed { index, device ->
            val profile = childProfiles[device.deviceId]
            val name = sfChildName(device, childProfiles)
            val (avatarBg, avatarFg) = sfAvatarColors(sn, index)
            SnCard(onClick = {
                if (!device.revoked) {
                    viewModel.setActiveDevice(device.deviceId)
                    navigate(Routes.DEVICE_OVERVIEW)
                }
            }) {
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
                            "1 device · " + when {
                                device.revoked -> "Revoked"
                                isDeviceOnline(device) -> "Online"
                                else -> "Offline"
                            },
                            color = sn.muted, fontSize = 13.sp, maxLines = 1
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null, tint = sn.muted,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SfInfoChip("${Format.durationMinutes(dailyLimit.toLong())} daily limit")
                    SfInfoChip(
                        "Bedtime " + sfClockCompact(bedtime)
                            .replace("pm", " PM").replace("am", " AM")
                    )
                    SfInfoChip(
                        if (blockedCount == 1) "1 app blocked"
                        else "$blockedCount apps blocked"
                    )
                }
            }
        }
        SfDashedBorder {
            SfDashedCard(
                onClick = { navigate(Routes.PAIR) },
                padding = 18,
                horizontalAlignment = Alignment.Start
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(sn.mint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Add, contentDescription = null,
                            tint = sn.primary, modifier = Modifier.size(24.dp)
                        )
                    }
                    Column {
                        Text(
                            "Add a child", color = sn.ink, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Then pair their phone or tablet",
                            color = sn.muted, fontSize = 13.sp
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SnCard {
            Text("Co-parent", color = sn.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Invite another parent or guardian to share the same rules and alerts.",
                color = sn.muted, fontSize = 13.sp, lineHeight = 19.sp
            )
            Spacer(Modifier.height(12.dp))
            SnMintButton(
                "Invite co-parent", { showInviteInfo = true },
                Modifier.fillMaxWidth(), height = 48
            )
        }
    }
    if (showInviteInfo) {
        SfInfoSheet(
            title = "Co-parent invites",
            body = "Co-parent accounts are not available yet. For now, rules and " +
                "alerts stay on this parent account.",
            onDismiss = { showInviteInfo = false }
        )
    }
}

/** Honest info sheet for design rows with no backend yet. */
@Composable
internal fun SfInfoSheet(title: String, body: String, onDismiss: () -> Unit) {
    val sn = snPalette()
    SfSheet(
        icon = Icons.Rounded.People, iconBg = sn.mint, iconFg = sn.deep,
        title = title, body = body, onDismiss = onDismiss
    ) {
        Spacer(Modifier.height(4.dp))
        SnPrimaryButton("Got it", onDismiss, Modifier.fillMaxWidth())
    }
}

// ------------------------------------------------------------ Activity log

private data class ActivityEntry(
    val key: String,
    val atMillis: Long,
    val kind: String, // alert / request / rule
    val title: String,
    val unread: Boolean,
    val alertId: Long?,
    val alertType: String,
    val commandStatus: String,
    val commandType: String
)

private fun sfCommandTitle(type: String, payload: String, child: String): String =
    when (type) {
        "SCREENSHOT_REQUEST" -> "You asked $child for a screenshot"
        "PHOTO_REQUEST" -> "You asked $child for a photo"
        "VIDEO_REQUEST" -> "You asked $child for a video"
        "GALLERY_SYNC", "GALLERY_DOWNLOAD" -> "You asked $child to share gallery photos"
        "SCREEN_SHARE_REQUEST" -> "You asked $child to share their screen"
        "CALL_REQUEST" -> "You called $child"
        "DIAL_REQUEST" -> "You asked $child's phone to call a number"
        "MESSAGE" -> "You sent $child a message"
        "REMINDER" -> "You sent $child a reminder"
        "PLAY_ALERT" -> "You rang $child's phone"
        "REQUEST_LOCATION" -> "You asked for $child's location"
        "REQUEST_STATUS" -> "You asked for $child's device status"
        "REQUEST_SYNC" -> "You asked $child's phone to sync"
        "INTERNET_PAUSE" ->
            if (payload == "on") "You paused internet" else "You resumed internet"
        "FLASHLIGHT_ON" -> "You turned the flashlight on"
        "FLASHLIGHT_OFF" -> "You turned the flashlight off"
        "OPEN_APP" -> "You opened an app on $child's phone"
        else -> type.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
    }

/** One honest timeline: real alerts + real remote requests, newest first. */
@Composable
fun ActivityLogScreen(viewModel: ParentViewModel, onBack: () -> Unit, navigate: (String) -> Unit) {
    val sn = snPalette()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val childProfiles by viewModel.childProfiles.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("all") }
    val activeDevice = devices.filter { it.paired && !it.revoked }.firstOrNull()
    val child = activeDevice?.let { sfChildName(it, childProfiles) } ?: "your child"

    val entries = remember(alerts, commands, child) {
        val fromAlerts = alerts.map { alert ->
            ActivityEntry(
                key = "a${alert.id}", atMillis = alert.createdAtMillis,
                kind = if (alert.type in setOf("SCREEN_TIME", "SAFETY")) "rule" else "alert",
                title = alert.title, unread = !alert.read, alertId = alert.id,
                alertType = alert.type, commandStatus = "", commandType = ""
            )
        }
        val fromCommands = commands.map { command ->
            ActivityEntry(
                key = "c${command.id}-${command.remoteId}",
                atMillis = command.createdAtMillis,
                kind = if (command.type == "INTERNET_PAUSE") "rule" else "request",
                title = sfCommandTitle(command.type, command.payload, child),
                unread = false, alertId = null, alertType = "",
                commandStatus = command.status, commandType = command.type
            )
        }
        (fromAlerts + fromCommands).sortedByDescending { it.atMillis }
    }
    val visible = when (filter) {
        "requests" -> entries.filter { it.kind == "request" }
        "rules" -> entries.filter { it.kind == "rule" }
        "alerts" -> entries.filter { it.kind == "alert" }
        else -> entries
    }

    SnScreen(gap = 14, bottomPadding = 28) {
        Column {
            SnHeader(title = "Activity log", onBack = onBack)
            Text(
                if (activeDevice != null) "Visible to you and $child"
                else "Your requests and alerts",
                color = sn.muted, fontSize = 13.sp,
                modifier = Modifier.padding(start = 56.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SnChip("All", filter == "all") { filter = "all" }
            SnChip("Requests", filter == "requests") { filter = "requests" }
            SnChip("Rule changes", filter == "rules") { filter = "rules" }
            SnChip("Alerts", filter == "alerts") { filter = "alerts" }
        }
        if (visible.isEmpty()) {
            SfEmpty(
                icon = Icons.Rounded.History,
                title = when {
                    !connected && entries.isEmpty() -> "No device connected"
                    filter == "requests" -> "No requests yet"
                    filter == "rules" -> "No rule changes yet"
                    filter == "alerts" -> "No alerts yet"
                    else -> "No activity yet"
                },
                body = if (!connected && entries.isEmpty()) {
                    "Pair a child device to see activity here."
                } else {
                    "Requests, rule changes and alerts will show up here."
                },
                buttonText = if (!connected && entries.isEmpty()) "Pair a device" else null,
                onButton = if (!connected && entries.isEmpty()) {
                    { navigate(Routes.PAIR) }
                } else {
                    null
                },
                modifier = Modifier.padding(vertical = 32.dp)
            )
        } else {
            SnCard(padding = 0) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    visible.forEachIndexed { index, entry ->
                        if (index > 0) SfDivider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 68.dp)
                                .clickable {
                                    if (entry.alertId != null) {
                                        viewModel.markAlertRead(entry.alertId)
                                        navigate(Routes.ALERTS)
                                    } else {
                                        navigate(Routes.COMMANDS)
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val (iconBg, iconFg) = when {
                                entry.kind == "rule" -> sfTileColors(sn, "apps")
                                entry.alertId != null ->
                                    alertBg(entry.alertType) to alertColor(entry.alertType)
                                else -> sfTileColors(sn, "screen")
                            }
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).background(iconBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (entry.alertId != null) {
                                        alertIcon(entry.alertType)
                                    } else {
                                        Icons.Rounded.History
                                    },
                                    contentDescription = null, tint = iconFg,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.title, color = sn.ink, fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold, lineHeight = 19.sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    sfDayTime(entry.atMillis), color = sn.muted,
                                    fontSize = 12.sp
                                )
                            }
                            when {
                                entry.unread -> SfPill(
                                    "New", sn.mint, sn.deep, height = 26
                                )
                                entry.kind == "rule" && entry.alertId == null -> SfPill(
                                    "Rule", sfGreyBg(sn), sfGreyFg(sn), height = 26
                                )
                                entry.commandStatus == "Pending" ||
                                    entry.commandStatus == "Processing" -> SfPill(
                                    "Waiting", sfAmberBg(sn), sfAmberFg(sn), height = 26
                                )
                                entry.commandStatus == "Completed" -> SfPill(
                                    "Done", sfGreenBg(sn), sfGreenFg(sn), height = 26
                                )
                                entry.commandStatus == "Failed" -> SfPill(
                                    "Failed", sfRoseBg(sn), sfRoseFg(sn), height = 26
                                )
                                entry.commandStatus.isNotBlank() -> SfPill(
                                    entry.commandStatus, sfGreyBg(sn), sfGreyFg(sn),
                                    height = 26
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------- Edit profile

@Composable
fun EditProfileScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val sn = snPalette()
    val sessionName by viewModel.sessionName.collectAsStateWithLifecycle()
    val sessionEmail by viewModel.sessionEmail.collectAsStateWithLifecycle()
    val parentPhoto by viewModel.parentProfilePhoto.collectAsStateWithLifecycle()
    val parentPhone by viewModel.parentPhone.collectAsStateWithLifecycle()
    val emailVerified by viewModel.emailVerified.collectAsStateWithLifecycle()
    var nameDraft by remember(sessionName) { mutableStateOf(sessionName ?: "") }
    var photoDraft by remember(parentPhoto) { mutableStateOf(parentPhoto) }
    var phoneDraft by remember(parentPhone) { mutableStateOf(parentPhone ?: "") }
    val pickProfilePhoto = rememberProfilePhotoPicker { photoDraft = it }

    Column(
        Modifier.fillMaxSize().background(sn.bg)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SnHeader(title = "Edit profile", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SfStatusMessage(viewModel)
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SfAvatar(
                    nameDraft, photoDraft, size = 96,
                    bg = sn.primary, fg = sn.onPrimary, fontSize = 38
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnMintButton(
                        "Change photo", { pickProfilePhoto() }, height = 44
                    )
                    if (!photoDraft.isNullOrBlank()) {
                        Box(
                            Modifier.height(44.dp).clip(RoundedCornerShape(14.dp))
                                .clickable { photoDraft = null }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Remove", color = sfRoseFg(sn), fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            SfField(
                label = "Name",
                value = nameDraft,
                onValueChange = { nameDraft = it.take(60) },
                placeholder = "Your name"
            )
            SfField(
                label = "Phone number",
                value = phoneDraft,
                onValueChange = {
                    phoneDraft = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }
                },
                placeholder = "Add your number",
                helper = "Only used to help you recover your account.",
                keyboardType = KeyboardType.Phone
            )
            if (!sessionEmail.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Email", color = sn.ink, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        Modifier.fillMaxWidth().height(56.dp)
                            .clip(RoundedCornerShape(16.dp)).background(sn.soft)
                            .border(1.dp, sn.border, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            sessionEmail!!, Modifier.weight(1f), color = sn.muted,
                            fontSize = 16.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        when (emailVerified) {
                            true -> SfPill(
                                "Verified", sfGreenBg(sn), sfGreenFg(sn),
                                sfGreenDot(sn), height = 24
                            )
                            false -> SfPill(
                                "Not verified", sfAmberBg(sn), sfAmberFg(sn),
                                height = 24
                            )
                            null -> Unit
                        }
                    }
                }
            }
        }
        SnPrimaryButton(
            "Save changes",
            {
                viewModel.saveParentProfile(nameDraft, photoDraft)
                viewModel.setParentPhone(phoneDraft)
            },
            Modifier.fillMaxWidth(), height = 56, radius = 18
        )
    }
}

// --------------------------------------------------------------- App update

@Composable
fun AppUpdateScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val sn = snPalette()
    val context = LocalContext.current
    val info by viewModel.updateInfo.collectAsStateWithLifecycle()
    val checking by viewModel.updateChecking.collectAsStateWithLifecycle()
    val message by viewModel.updateMessage.collectAsStateWithLifecycle()
    val available by viewModel.updateAvailable.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.checkForUpdate(manual = false) }

    SnScreen(gap = 16, bottomPadding = 28) {
        SnHeader(title = "App update", onBack = onBack)
        SnCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Installed version", color = sn.muted, fontSize = 13.sp)
                    Text(
                        viewModel.appVersionName, color = sn.ink, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                when {
                    available -> SfPill("Update available", sfAmberBg(sn), sfAmberFg(sn))
                    checking -> SfPill("Checking…", sfGreyBg(sn), sfGreyFg(sn))
                    info != null -> SfPill("Up to date", sfGreenBg(sn), sfGreenFg(sn))
                    else -> SfPill("Not checked yet", sfGreyBg(sn), sfGreyFg(sn))
                }
            }
        }
        // Teal new-version card (Update design). No download progress or
        // size exists in the real flow, so none is shown.
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(sn.primary).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                if (available) "New version" else "Latest version",
                color = sn.onPrimary.copy(alpha = 0.9f),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold
            )
            Text(
                info?.version ?: if (checking) "Checking…" else "—",
                color = sn.onPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                lineHeight = 33.sp
            )
            Text(
                when {
                    available -> "Your data and rules stay as they are."
                    checking -> "Looking for a newer Safenest release."
                    info != null -> "You already have the latest version."
                    else -> message ?: "Tap below to check for a newer version."
                },
                color = sn.onPrimary.copy(alpha = 0.95f), fontSize = 14.sp,
                lineHeight = 20.sp
            )
            if (available) {
                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier.fillMaxWidth().height(48.dp)
                        .clip(RoundedCornerShape(14.dp)).background(Color.White)
                        .clickable { openUpdateDownload(context, viewModel) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Download update", color = Color(0xFF0B4F4A),
                        fontSize = 15.sp, fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    Modifier.fillMaxWidth().height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                        .clickable {
                            viewModel.dismissUpdateBanner()
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Later", color = Color.White, fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier.fillMaxWidth().height(48.dp)
                        .clip(RoundedCornerShape(14.dp)).background(Color.White)
                        .clickable(enabled = !checking) {
                            viewModel.checkForUpdate(manual = true)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (checking) "Checking…" else "Check for updates",
                        color = Color(0xFF0B4F4A), fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (message != null && !available) {
            Text(message!!, color = sn.muted, fontSize = 13.sp)
        }
        if (available) {
            SnCard {
                Text(
                    "Before you update", color = sn.ink, fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                listOf(
                    "The update installs over this app — no need to uninstall.",
                    "Your account, paired devices and rules stay as they are."
                ).forEach { note ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 3.dp)
                    ) {
                        Box(
                            Modifier.padding(top = 7.dp).size(8.dp)
                                .clip(CircleShape).background(sn.primary)
                        )
                        Text(note, color = sn.ink, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------- First-run welcome

/** HomeEmpty body: teal setup card, 3 steps, openness note, How it works. */
@Composable
fun FirstRunWelcome(onPair: () -> Unit) {
    val sn = snPalette()
    var showHow by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(sn.primary).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            "Step 1 of 3", color = sn.onPrimary.copy(alpha = 0.9f),
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold
        )
        Text(
            "Let's set up your first child device", color = sn.onPrimary,
            fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                    .background(Color.White)
            )
            repeat(2) {
                Box(
                    Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF4FA39B))
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().height(52.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color.White)
                .clickable { onPair() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Pair a device", color = Color(0xFF0B4F4A), fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
    SnCard(padding = 0) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            val steps = listOf(
                Triple("1", "Install Safenest", "On your child's phone, choose Child mode."),
                Triple("2", "Pair with a code or QR", "Takes about a minute on both phones."),
                Triple(
                    "3", "Choose rules together",
                    "Screen time, apps, bedtime and location."
                )
            )
            steps.forEachIndexed { index, (number, title, sub) ->
                if (index > 0) SfDivider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .background(if (index == 0) sn.primary else sn.mint),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            number,
                            color = if (index == 0) sn.onPrimary else sn.deep,
                            fontSize = 15.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    Column {
                        Text(
                            title, color = sn.ink, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(sub, color = sn.muted, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(sn.mint).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box {
            Icon(
                Icons.Rounded.Shield, contentDescription = null, tint = sn.deep,
                modifier = Modifier.size(24.dp)
            )
            Box(
                Modifier.align(Alignment.Center).size(6.dp).clip(CircleShape)
                    .background(sn.orange)
            )
        }
        Column {
            Text(
                "Built to be open with your child", color = sn.deep,
                fontSize = 15.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "Your child sees which rules are on and when you ask for " +
                    "something. Nothing is hidden.",
                color = sn.deep, fontSize = 13.sp, lineHeight = 19.sp
            )
        }
    }
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
            .clickable { showHow = true },
        contentAlignment = Alignment.Center
    ) {
        Text(
            "How it works", color = sn.deep, fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
    if (showHow) {
        SfSheet(
            icon = Icons.Rounded.Shield, iconBg = sn.mint, iconFg = sn.deep,
            title = "How it works",
            body = "Pair your child's phone with a code or QR, then choose " +
                "rules together — screen time, apps, bedtime and location. " +
                "Your child sees every rule and every request, and chooses " +
                "Allow or Not now when you ask them to share something.",
            onDismiss = { showHow = false }
        ) {
            Spacer(Modifier.height(4.dp))
            SnPrimaryButton("Pair a device", {
                showHow = false
                onPair()
            }, Modifier.fillMaxWidth())
            SnMintButton("Cancel", { showHow = false }, Modifier.fillMaxWidth(), soft = true)
        }
    }
}

// ------------------------------------------------------------------- Sheets

/** Design confirm sheet (SheetSignOut / SheetUnpair / revoke). */
@Composable
fun ConfirmSheet(
    title: String,
    message: String,
    confirmText: String,
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancelText: String = "Cancel",
    icon: ImageVector? = null,
    infoLabel: String? = null,
    infoValue: String? = null
) {
    val sn = snPalette()
    SfSheet(
        icon = icon ?: if (danger) Icons.Rounded.Delete else Icons.Rounded.Lock,
        iconBg = if (danger) sfRoseBg(sn) else sn.mint,
        iconFg = if (danger) sfRoseFg(sn) else sn.deep,
        title = title,
        body = message,
        onDismiss = onDismiss
    ) {
        if (infoLabel != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(sn.bg).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    infoLabel, Modifier.weight(1f), color = sn.ink,
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (infoValue != null) {
                    Text(infoValue, color = sn.muted, fontSize = 14.sp, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (danger) {
                Box(
                    Modifier.fillMaxWidth().height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFC62828))
                        .clickable { onConfirm() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        confirmText, color = Color.White, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                SnPrimaryButton(confirmText, onConfirm, Modifier.fillMaxWidth())
            }
            SnMintButton(cancelText, onDismiss, Modifier.fillMaxWidth(), soft = true)
        }
    }
}

/**
 * SheetAsk design: confirm before asking the child device to share.
 * Nothing is sent unless the child allows it on their phone.
 */
@Composable
fun AskShareSheet(
    viewModel: ParentViewModel,
    kind: String,
    childName: String,
    onDismiss: () -> Unit
) {
    val sn = snPalette()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val online by viewModel.childOnline.collectAsStateWithLifecycle()
    val noun = when (kind) {
        "photo" -> "a photo"
        "video" -> "a video"
        "gallery" -> "gallery photos"
        else -> "a screenshot"
    }
    val icon = when (kind) {
        "photo" -> Icons.Rounded.PhotoLibrary
        "video" -> Icons.Rounded.Videocam
        "gallery" -> Icons.Rounded.FolderShared
        else -> Icons.Rounded.Screenshot
    }
    SfSheet(
        icon = icon, iconBg = sn.mint, iconFg = sn.deep,
        title = "Ask $childName to share $noun?",
        onDismiss = onDismiss
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(sn.bg).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "What $childName will see", color = sn.ink, fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                when {
                    !connected -> "No device is connected yet. Pair a device first."
                    !online -> "$childName's device is offline. The request can " +
                        "only be sent while it is online."
                    else -> "A notification on their phone: \"Mom or Dad asked " +
                        "you to share $noun.\" They tap Allow or Not now."
                },
                color = sn.muted, fontSize = 14.sp, lineHeight = 20.sp
            )
            Text(
                "Nothing is sent unless they allow it. This request is saved " +
                    "in the activity log for both of you.",
                color = sn.muted, fontSize = 14.sp, lineHeight = 20.sp
            )
        }
        Spacer(Modifier.height(2.dp))
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SnPrimaryButton(
                "Send request",
                {
                    when (kind) {
                        "photo" -> viewModel.requestPhoto()
                        "video" -> viewModel.requestVideo()
                        "gallery" -> viewModel.requestGallerySync()
                        else -> viewModel.requestScreenshot()
                    }
                    onDismiss()
                },
                Modifier.fillMaxWidth(),
                enabled = connected && online
            )
            SnMintButton("Cancel", onDismiss, Modifier.fillMaxWidth(), soft = true)
        }
    }
}

/** Front/back camera choice in design sheet chrome. */
@Composable
internal fun SfCameraSheet(
    title: String,
    onDismiss: () -> Unit,
    onChoose: (String) -> Unit
) {
    val sn = snPalette()
    SfSheet(
        icon = Icons.Rounded.PhotoLibrary, iconBg = sn.mint, iconFg = sn.deep,
        title = title,
        body = "Your child sees the camera open and can decline.",
        onDismiss = onDismiss
    ) {
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SnPrimaryButton("Back camera", { onChoose("back") }, Modifier.fillMaxWidth())
            SnMintButton("Front camera", { onChoose("front") }, Modifier.fillMaxWidth())
            SnMintButton("Cancel", onDismiss, Modifier.fillMaxWidth(), soft = true)
        }
    }
}

/** Quick daily-limit sheet; full controls stay on the Screen time screen. */
@Composable
fun ScreenTimeSheet(viewModel: ParentViewModel, onOpenFull: () -> Unit, onDismiss: () -> Unit) {
    val sn = snPalette()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val bedtime by viewModel.bedtime.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val todayMinutes = todayUsage.sumOf { it.foregroundMillis } / 60000
    SfSheet(
        icon = Icons.Rounded.AccessTime, iconBg = sn.mint, iconFg = sn.deep,
        title = "Screen time",
        body = "${Format.durationMinutes(todayMinutes)} today · limit " +
            Format.durationMinutes(dailyLimit.toLong()) +
            if (bedtime.isNotBlank()) " · bedtime ${sfClockCompact(bedtime)}" else "",
        onDismiss = onDismiss
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Daily limit", color = sn.ink, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(60, 120, 180, 240).forEach { minutes ->
                    SnChip(
                        Format.durationMinutes(minutes.toLong()),
                        dailyLimit == minutes
                    ) { viewModel.setDailyLimit(minutes) }
                }
            }
            Spacer(Modifier.height(2.dp))
            SnPrimaryButton("Open screen time", onOpenFull, Modifier.fillMaxWidth())
            SnMintButton("Done", onDismiss, Modifier.fillMaxWidth(), soft = true)
        }
    }
}

/** Small people icon row used by Profile links to Children. */
@Composable
internal fun ProfileLinkRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    SfRow(icon = icon, label = label, value = value, onClick = onClick)
}
