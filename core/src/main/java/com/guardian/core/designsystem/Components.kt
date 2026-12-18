package com.guardian.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.border
import androidx.compose.ui.unit.Dp
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardian.core.logic.Format

enum class DeviceConnectionStatus { ONLINE, OFFLINE, SYNCING, PERMISSION_REQUIRED }

/** Card chrome: surface fill, 1dp border, subtle shadow, [GuardianRadius.card] corners. */
@Composable
private fun guardianCardColors() = CardDefaults.cardColors(
    containerColor = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurface
)

@Composable
private fun guardianCardBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun guardianCardElevation() = CardDefaults.cardElevation(
    defaultElevation = 0.dp,
    pressedElevation = 0.dp
)

@Composable
private fun IconBadge(icon: ImageVector, contentDescription: String?, tint: Color = GuardianColors.Primary) {
    Box(
        Modifier.size(40.dp).background(tint.copy(alpha = 0.12f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun GuardianLogo(modifier: Modifier = Modifier, sizeDp: Int = 72) {
    Image(
        painter = painterResource(com.guardian.core.R.drawable.safenest_logo),
        contentDescription = "Safenest logo",
        contentScale = ContentScale.Crop,
        modifier = modifier.size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp / 4).dp))
            .semantics { contentDescription = "Safenest logo" }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardianTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(44.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = MaterialTheme.colorScheme.onBackground
        )
    )
}

@Composable
fun PremiumButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(GuardianSpacing.buttonHeight),
        shape = RoundedCornerShape(GuardianRadius.button),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.Bold, fontSize = 17.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    bold: Boolean = false,
    cornerRadius: Dp = GuardianRadius.button
) {
    // Design secondary action: mint fill (#DDF1EE) with deep-teal text
    // (#0B4F4A); dark theme uses HomeDark #0F3B36 / #7EE8D8 via the scheme.
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(GuardianSpacing.buttonHeight),
        shape = RoundedCornerShape(cornerRadius),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        Text(text, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(GuardianRadius.card),
        colors = guardianCardColors(),
        border = guardianCardBorder(),
        elevation = guardianCardElevation()
    ) {
        Column(Modifier.padding(GuardianSpacing.cardPadding)) { content() }
    }
}

/** Small rounded status label, e.g. StatusPill("Online", GuardianColors.Success). */
@Composable
fun StatusPill(
    text: String,
    color: Color = GuardianColors.Primary,
    modifier: Modifier = Modifier,
    showDot: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(28.dp)
            .background(color.copy(alpha = 0.13f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp)
            .semantics { contentDescription = text }
    ) {
        if (showDot) {
            Box(Modifier.size(8.dp).background(color, CircleShape))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Pill for remote-command status: Pending/Sent/Processing orange, Completed green, Failed red. */
@Composable
fun CommandStatusPill(status: String, modifier: Modifier = Modifier) {
    val label = status.trim().ifBlank { "Pending" }
    val color = when (label.lowercase()) {
        "pending", "sent", "processing", "queued", "in progress", "waiting" -> GuardianColors.Warning
        "completed", "complete", "done", "success", "succeeded", "delivered" -> GuardianColors.Success
        "failed", "failure", "error", "declined", "rejected", "cancelled", "canceled" -> GuardianColors.Danger
        else -> GuardianColors.Primary
    }
    StatusPill(text = label, color = color, modifier = modifier, showDot = true)
}

/** Section title row with an optional trailing action ("See all"). */
@Composable
fun SectionHeader(
    title: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (actionText != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionText, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun ConnectionIndicator(status: DeviceConnectionStatus) {
    val (color, label) = when (status) {
        DeviceConnectionStatus.ONLINE -> GuardianColors.Success to "ONLINE"
        DeviceConnectionStatus.OFFLINE -> GuardianColors.Danger to "OFFLINE"
        DeviceConnectionStatus.SYNCING -> GuardianColors.Warning to "SYNCING"
        DeviceConnectionStatus.PERMISSION_REQUIRED -> GuardianColors.Warning to "PERMISSION REQUIRED"
    }
    StatusPill(text = label, color = color, showDot = true)
}

/** Circular teal avatar showing the first letter of [name] (Main header). */
@Composable
fun AvatarInitial(name: String, sizeDp: Int = 48, modifier: Modifier = Modifier) {
    val initial = name.trim().firstOrNull()?.uppercase() ?: "?"
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center
    ) {
        Text(
            initial,
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = (sizeDp * 0.41f).sp
        )
    }
}

/**
 * Tappable premium card for a quick control (flashlight, screenshot, …).
 * [status] is shown as a pill; common values (On/Off/Enabled/Pending…)
 * are coloured automatically.
 */
@Composable
fun QuickControlCard(
    title: String,
    desc: String,
    status: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor = when (status.trim().lowercase()) {
        "on", "enabled", "active", "online", "completed", "granted", "allowed" -> GuardianColors.Success
        "off", "disabled", "offline", "blocked", "not granted" -> GuardianColors.Slate
        "pending", "sent", "processing", "waiting" -> GuardianColors.Warning
        "failed", "error" -> GuardianColors.Danger
        else -> GuardianColors.Primary
    }
    Card(
        modifier = modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = guardianCardColors(),
        border = guardianCardBorder(),
        elevation = guardianCardElevation()
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge(icon, contentDescription = title)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (desc.isNotBlank()) {
                    Text(
                        desc,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (status.isNotBlank()) {
                StatusPill(text = status, color = statusColor)
                Spacer(Modifier.width(4.dp))
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Tappable settings row with optional icon badge and chevron. */
@Composable
fun SettingRow(
    title: String,
    subtitle: String = "",
    icon: ImageVector? = null,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().clickable { onClick() }
            .heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconBadge(icon, contentDescription = title)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 15.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Circular progress ring with a centred [label] and optional [sublabel]. */
@Composable
fun ProgressRing(
    fraction: Float,
    label: String,
    sublabel: String = "",
    modifier: Modifier = Modifier,
    sizeDp: Int = 112,
    color: Color = GuardianColors.Primary
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = modifier.size(sizeDp.dp)
            .semantics { contentDescription = "$label $sublabel".trim() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (clamped > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * clamped,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (sublabel.isNotBlank()) {
                Text(
                    sublabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun DeviceStatusCard(
    deviceName: String,
    model: String,
    status: DeviceConnectionStatus,
    batteryPercent: Int,
    networkType: String,
    lastSyncMillis: Long,
    onClick: (() -> Unit)? = null
) {
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AvatarInitial(name = deviceName, sizeDp = 52)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    deviceName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    model,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ConnectionIndicator(status)
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(
                text = "Battery $batteryPercent%",
                color = if (batteryPercent in 1..20) GuardianColors.Danger else GuardianColors.Success
            )
            if (networkType.isNotBlank()) StatusPill(text = networkType, color = GuardianColors.Primary)
            StatusPill(
                text = "Synced ${Format.relativeTime(lastSyncMillis, System.currentTimeMillis())}",
                color = GuardianColors.Slate
            )
        }
    }
}

@Composable
fun StatCard(title: String, value: String, subtitle: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(GuardianRadius.card),
        colors = guardianCardColors(),
        border = guardianCardBorder(),
        elevation = guardianCardElevation()
    ) {
        Column(Modifier.padding(GuardianSpacing.cardPadding)) {
            IconBadge(icon, contentDescription = title)
            Spacer(Modifier.height(12.dp))
            Text(value, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun BatteryCard(percent: Int, modifier: Modifier = Modifier) {
    val clamped = percent.coerceIn(0, 100)
    SectionCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(
                fraction = clamped / 100f,
                label = "$clamped%",
                sublabel = "Battery",
                sizeDp = 92,
                color = if (clamped <= 20) GuardianColors.Danger else GuardianColors.Success
            )
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text("Battery", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (clamped <= 20) "Low" else "OK",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { clamped / 100f },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = if (clamped <= 20) GuardianColors.Danger else GuardianColors.Success,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun UsageStatisticsCard(title: String, usedMinutes: Long, limitMinutes: Long, modifier: Modifier = Modifier) {
    val overLimit = limitMinutes > 0 && usedMinutes >= limitMinutes
    SectionCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (overLimit) StatusPill(text = "Limit reached", color = GuardianColors.Danger)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "${Format.durationMinutes(usedMinutes)} of ${Format.durationMinutes(limitMinutes)}",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = {
                if (limitMinutes <= 0) 0f else (usedMinutes.toFloat() / limitMinutes).coerceIn(0f, 1f)
            },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = if (overLimit) GuardianColors.Danger else GuardianColors.Primary,
            trackColor = MaterialTheme.colorScheme.outlineVariant,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
fun LocationCard(
    sharingEnabled: Boolean,
    latitude: Double?,
    longitude: Double?,
    updatedAtMillis: Long,
    onClick: (() -> Unit)? = null
) {
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                Icons.Rounded.LocationOn,
                contentDescription = "Location",
                tint = if (sharingEnabled) GuardianColors.Primary else GuardianColors.Slate
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Location", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                when {
                    !sharingEnabled -> Text(
                        "Sharing off",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    latitude == null || longitude == null -> Text(
                        "No location yet",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    else -> {
                        Text(String.format("%.5f, %.5f", latitude, longitude), fontWeight = FontWeight.Bold)
                        Text(
                            "Updated ${Format.relativeTime(updatedAtMillis, System.currentTimeMillis())}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            StatusPill(
                text = if (sharingEnabled) "Sharing on" else "Off",
                color = if (sharingEnabled) GuardianColors.Success else GuardianColors.Slate,
                showDot = true
            )
        }
    }
}

@Composable
fun PermissionStatusCard(
    title: String,
    description: String = "",
    granted: Boolean,
    onRequest: () -> Unit
) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                if (granted) Icons.Rounded.Check else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (granted) GuardianColors.Success else GuardianColors.Warning
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (description.isNotBlank()) {
                    Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!granted) {
                TextButton(onClick = onRequest) {
                    Text("Grant", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            } else {
                StatusPill(text = "Granted", color = GuardianColors.Success)
            }
        }
    }
}

data class FeatureItem(val title: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
fun FeatureGrid(items: List<FeatureItem>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowItems.forEach { item ->
                    Card(
                        modifier = Modifier.weight(1f).clickable { item.onClick() },
                        shape = RoundedCornerShape(20.dp),
                        colors = guardianCardColors(),
                        border = guardianCardBorder(),
                        elevation = guardianCardElevation()
                    ) {
                        Column(
                            Modifier.padding(12.dp).fillMaxWidth().heightIn(min = 76.dp)
                        ) {
                            Box(
                                Modifier.size(40.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    item.icon,
                                    contentDescription = item.title,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                item.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Canvas bar chart with blue gradient bars; labels shown under bars. */
@Composable
fun BarChart(values: List<Long>, labels: List<String>, modifier: Modifier = Modifier) {
    Column(modifier) {
        if (values.isEmpty() || values.all { it <= 0L }) {
            Box(
                Modifier.fillMaxWidth().height(140.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "No data yet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            val baselineColor = MaterialTheme.colorScheme.outlineVariant
            Canvas(Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = "Usage chart" }) {
                val maxValue = (values.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
                val slotWidth = size.width / values.size
                val barWidth = slotWidth * 0.55f
                values.forEachIndexed { index, value ->
                    val barHeight = ((value.toFloat() / maxValue) * (size.height - 16f)).coerceAtLeast(4f)
                    drawRoundRect(
                        color = GuardianColors.Primary,
                        topLeft = Offset(index * slotWidth + (slotWidth - barWidth) / 2f, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, size.height - 1f),
                    end = Offset(size.width, size.height - 1f),
                    strokeWidth = 2f
                )
            }
        }
        if (labels.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                val slots = maxOf(values.size, labels.size).coerceAtLeast(1)
                repeat(slots) { index ->
                    Text(
                        labels.getOrNull(index) ?: "",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Simple Canvas bar chart. Values are minutes; labels shown under bars. */
@Composable
fun ActivityChart(values: List<Long>, labels: List<String>, modifier: Modifier = Modifier) {
    BarChart(values = values, labels = labels, modifier = modifier)
}

@Composable
fun DeviceListItem(name: String, subtitle: String, status: DeviceConnectionStatus, onClick: () -> Unit) {
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AvatarInitial(name = name, sizeDp = 48)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ConnectionIndicator(status)
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun LoadingAnimation(message: String = "Loading…") {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun EmptyState(title: String, message: String = "", actionText: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(64.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (message.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            PremiumButton(actionText, onAction)
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: (() -> Unit)? = null) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Warning, contentDescription = null, tint = GuardianColors.Danger)
            Spacer(Modifier.width(12.dp))
            Text(message, Modifier.weight(1f), color = GuardianColors.Danger)
            if (onRetry != null) {
                TextButton(onClick = onRetry) {
                    Text("Retry", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(GuardianRadius.card),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(title, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingToggleRow(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .height(GuardianSpacing.rowMinHeight)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title, fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked && enabled,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline
            )
        )
    }
}
