package com.guardian.parental.ui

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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.EmptyState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.logic.Format
import com.guardian.parental.viewmodel.ParentViewModel

/*
 * Safenest v1.6.0 screens that had no dedicated UI before: Children,
 * Activity log, Edit profile, App update, the first-run welcome state
 * and the design's bottom sheets (sign out / unpair / ask to share /
 * screen time). Everything here reads the existing real flows only —
 * empty states stay honest, nothing is invented.
 */

// ---------------------------------------------------------------- Children

/** Children = the paired child devices, with their synced child profile. */
@Composable
fun ChildrenScreen(viewModel: ParentViewModel, onBack: () -> Unit, navigate: (String) -> Unit) {
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val childProfiles by viewModel.childProfiles.collectAsStateWithLifecycle()
    val paired = devices.filter { it.paired && !it.revoked }
    val active = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()

    ScreenScaffold(title = "Children", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusMessageCard(viewModel)
            if (devices.isEmpty()) {
                EmptyState(
                    title = "No children yet",
                    message = "Pair a child device to see it here.",
                    actionText = "Pair a device",
                    onAction = { navigate(Routes.PAIR) }
                )
            } else {
                PremiumButton(
                    text = "Pair another device",
                    onClick = { navigate(Routes.PAIR) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.Link
                )
                devices.forEach { device ->
                    val profile = childProfiles[device.deviceId]
                    val name = profile?.first?.takeIf { it.isNotBlank() } ?: device.deviceName
                    val online = isDeviceOnline(device)
                    SectionCard(onClick = {
                        if (!device.revoked) {
                            viewModel.setActiveDevice(device.deviceId)
                            navigate(Routes.DEVICE_OVERVIEW)
                        }
                    }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (profile != null &&
                                (profile.first.isNotBlank() || profile.second.isNotBlank())
                            ) {
                                ProfileAvatar(
                                    profile.first.ifBlank { device.deviceName },
                                    profile.second.ifBlank { null },
                                    sizeDp = 52
                                )
                            } else {
                                Box(
                                    Modifier.size(52.dp).background(
                                        Brush.linearGradient(
                                            listOf(GuardianBlue, GuardianColors.Accent)
                                        ),
                                        RoundedCornerShape(16.dp)
                                    ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Smartphone, contentDescription = null,
                                        tint = Color.White, modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    name, fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    device.model.ifBlank { "Model unavailable" },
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
                                if (active?.deviceId == device.deviceId && !device.revoked) {
                                    Spacer(Modifier.height(6.dp))
                                    GPill("ACTIVE", GuardianBlue)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            ChildFact(
                                Icons.Rounded.Bolt,
                                if (device.batteryPercent > 0) "${device.batteryPercent}%"
                                else "Battery unknown"
                            )
                            ChildFact(
                                Icons.Rounded.Sync,
                                "Synced " + Format.relativeTime(
                                    device.lastSyncMillis, System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ChildFact(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = GuardianBlue, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

// ------------------------------------------------------------ Activity log

private data class ActivityEntry(
    val key: String,
    val atMillis: Long,
    val isAlert: Boolean,
    val title: String,
    val subtitle: String,
    val unread: Boolean,
    val alertId: Long?,
    val alertType: String,
    val commandStatus: String
)

/** One honest timeline: real alerts + real remote requests, newest first. */
@Composable
fun ActivityLogScreen(viewModel: ParentViewModel, onBack: () -> Unit, navigate: (String) -> Unit) {
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val commands by viewModel.commands.collectAsStateWithLifecycle()
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("all") } // all / alerts / requests

    val entries = remember(alerts, commands) {
        val fromAlerts = alerts.map { alert ->
            ActivityEntry(
                key = "a${alert.id}", atMillis = alert.createdAtMillis, isAlert = true,
                title = alert.title,
                subtitle = alert.body.ifBlank { alert.type },
                unread = !alert.read, alertId = alert.id,
                alertType = alert.type, commandStatus = ""
            )
        }
        val fromCommands = commands.map { command ->
            ActivityEntry(
                key = "c${command.id}-${command.remoteId}",
                atMillis = command.createdAtMillis, isAlert = false,
                title = command.type.replace('_', ' ').lowercase()
                    .replaceFirstChar { it.uppercase() },
                subtitle = command.resultText.ifBlank { "Request to child device" },
                unread = false, alertId = null, alertType = "",
                commandStatus = command.status
            )
        }
        (fromAlerts + fromCommands).sortedByDescending { it.atMillis }
    }
    val visible = when (filter) {
        "alerts" -> entries.filter { it.isAlert }
        "requests" -> entries.filter { !it.isAlert }
        else -> entries
    }

    ScreenScaffold(title = "Activity log", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "all" to "All (${entries.size})",
                    "alerts" to "Alerts (${alerts.size})",
                    "requests" to "Requests (${commands.size})"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(label) }
                    )
                }
            }
            if (visible.isEmpty()) {
                EmptyState(
                    title = when {
                        !connected && entries.isEmpty() -> "No device connected"
                        filter == "alerts" -> "No alerts yet"
                        filter == "requests" -> "No requests yet"
                        else -> "No activity yet"
                    },
                    message = if (!connected && entries.isEmpty()) {
                        "Pair a child device to see activity here."
                    } else "",
                    actionText = if (!connected && entries.isEmpty()) "Pair a device" else null,
                    onAction = if (!connected && entries.isEmpty()) {
                        { navigate(Routes.PAIR) }
                    } else null
                )
            } else {
                visible.forEach { entry ->
                    SectionCard(onClick = {
                        if (entry.isAlert && entry.alertId != null) {
                            viewModel.markAlertRead(entry.alertId)
                            navigate(Routes.NOTIFICATIONS)
                        } else {
                            navigate(Routes.COMMANDS)
                        }
                    }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val tint = if (entry.isAlert) alertColor(entry.alertType)
                            else GuardianBlue
                            Box(
                                Modifier.size(42.dp).background(
                                    tint.copy(alpha = 0.15f), RoundedCornerShape(14.dp)
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (entry.isAlert) alertIcon(entry.alertType)
                                    else Icons.Rounded.History,
                                    contentDescription = null, tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.title,
                                    fontWeight = if (entry.unread) FontWeight.Bold
                                    else FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    entry.subtitle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    Format.relativeTime(
                                        entry.atMillis, System.currentTimeMillis()
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (entry.isAlert) {
                                if (entry.unread) {
                                    Box(
                                        Modifier.size(9.dp)
                                            .background(GuardianBlue, CircleShape)
                                    )
                                }
                            } else {
                                GCommandPill(entry.commandStatus)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ------------------------------------------------------------- Edit profile

@Composable
fun EditProfileScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val sessionName by viewModel.sessionName.collectAsStateWithLifecycle()
    val sessionEmail by viewModel.sessionEmail.collectAsStateWithLifecycle()
    val parentPhoto by viewModel.parentProfilePhoto.collectAsStateWithLifecycle()
    val parentPhone by viewModel.parentPhone.collectAsStateWithLifecycle()
    var nameDraft by remember(sessionName) { mutableStateOf(sessionName ?: "") }
    var photoDraft by remember(parentPhoto) { mutableStateOf(parentPhoto) }
    var phoneDraft by remember(parentPhone) { mutableStateOf(parentPhone ?: "") }
    val pickProfilePhoto = rememberProfilePhotoPicker { photoDraft = it }

    ScreenScaffold(title = "Edit profile", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StatusMessageCard(viewModel)
            ProfileAvatar(nameDraft, photoDraft, sizeDp = 88)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(text = "Change photo", onClick = { pickProfilePhoto() })
                if (!photoDraft.isNullOrBlank()) {
                    TextButton(onClick = { photoDraft = null }) { Text("Remove") }
                }
            }
            SectionCard {
                OutlinedTextField(
                    shape = RoundedCornerShape(18.dp),
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(60) },
                    label = { Text("My name") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    shape = RoundedCornerShape(18.dp),
                    value = phoneDraft,
                    onValueChange = {
                        phoneDraft = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }
                    },
                    label = { Text("My phone number") },
                    leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                if (!sessionEmail.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        sessionEmail!!,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            PremiumButton(
                text = "Save profile",
                onClick = {
                    viewModel.saveParentProfile(nameDraft, photoDraft)
                    viewModel.setParentPhone(phoneDraft)
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

// --------------------------------------------------------------- App update

@Composable
fun AppUpdateScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val info by viewModel.updateInfo.collectAsStateWithLifecycle()
    val checking by viewModel.updateChecking.collectAsStateWithLifecycle()
    val message by viewModel.updateMessage.collectAsStateWithLifecycle()
    val available by viewModel.updateAvailable.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.checkForUpdate(manual = false) }

    ScreenScaffold(title = "App update", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(84.dp).background(
                    GuardianBlue.copy(alpha = 0.12f), RoundedCornerShape(24.dp)
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (available) Icons.Rounded.SystemUpdate else Icons.Rounded.CheckCircle,
                    contentDescription = null, tint = GuardianBlue,
                    modifier = Modifier.size(42.dp)
                )
            }
            Text(
                when {
                    available -> "Update available"
                    checking -> "Checking for updates…"
                    info != null -> "You're up to date"
                    else -> "Safenest"
                },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )
            SectionCard {
                UpdateRow("Current version", "v${viewModel.appVersionName}")
                UpdateRow(
                    "Latest version",
                    info?.tag ?: if (checking) "Checking…" else "Not checked yet"
                )
                if (message != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        message!!,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (available) {
                PremiumButton(
                    text = "Download Safenest ${info?.tag ?: ""}".trim(),
                    onClick = { openUpdateDownload(context, viewModel) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.SystemUpdate
                )
            }
            SecondaryButton(
                text = if (checking) "Checking…" else "Check for updates",
                onClick = { viewModel.checkForUpdate(manual = true) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun UpdateRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

// ------------------------------------------------------- First-run welcome

/** Home before any device is paired: welcome + pair, no empty stat cards. */
@Composable
fun FirstRunWelcome(onPair: () -> Unit) {
    SectionCard {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GuardianLogo(sizeDp = 72)
            Text(
                "Welcome to Safenest",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )
            Text(
                "Pair your child's device to get started.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PremiumButton(
                text = "Pair a device",
                onClick = onPair,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Link
            )
        }
    }
    SectionCard {
        listOf(
            "1" to "Install Safenest on the child phone",
            "2" to "Enter the pairing code there",
            "3" to "Approve the setup on that phone"
        ).forEach { (step, label) ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(28.dp)
                        .background(GuardianBlue.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(step, color = GuardianBlue, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Text(label, Modifier.weight(1f))
            }
        }
    }
}

// ------------------------------------------------------------------- Sheets

/** Design confirm sheet (sign out / unpair / revoke). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmSheet(
    title: String,
    message: String,
    confirmText: String,
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                title, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (danger) GuardianColors.Danger
                else MaterialTheme.colorScheme.onSurface
            )
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PremiumButton(
                text = confirmText, onClick = onConfirm,
                modifier = Modifier.fillMaxWidth()
            )
            SecondaryButton(
                text = "Cancel", onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Ask the child device to share something into Shared. Online only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AskShareSheet(viewModel: ParentViewModel, onDismiss: () -> Unit) {
    val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
    val online by viewModel.childOnline.collectAsStateWithLifecycle()
    ModalBottomSheet(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "Ask to share",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
            )
            Text(
                when {
                    !connected -> "No device connected"
                    !online -> "Device offline"
                    else -> "The child device is asked first."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            AskShareRow(Icons.Rounded.Screenshot, "Screenshot", online) {
                viewModel.requestScreenshot(); onDismiss()
            }
            AskShareRow(Icons.Rounded.CameraAlt, "Photo (back camera)", online) {
                viewModel.requestPhoto(); onDismiss()
            }
            AskShareRow(Icons.Rounded.Videocam, "Video (back camera)", online) {
                viewModel.requestVideo(); onDismiss()
            }
            AskShareRow(Icons.Rounded.PhotoLibrary, "Gallery index", online) {
                viewModel.requestGallerySync(); onDismiss()
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AskShareRow(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, contentDescription = null,
            tint = if (enabled) GuardianBlue
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Quick daily-limit sheet; full controls stay on the Screen time screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTimeSheet(viewModel: ParentViewModel, onOpenFull: () -> Unit, onDismiss: () -> Unit) {
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val bedtime by viewModel.bedtime.collectAsStateWithLifecycle()
    val todayUsage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val todayMinutes = todayUsage.sumOf { it.foregroundMillis } / 60000
    ModalBottomSheet(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.AccessTime, contentDescription = null,
                    tint = GuardianBlue, modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Screen time",
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold
                )
            }
            Text(
                "${Format.durationMinutes(todayMinutes)} today • limit " +
                    Format.durationMinutes(dailyLimit.toLong()) +
                    if (bedtime.isNotBlank()) " • bedtime $bedtime" else "",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Text("Daily limit", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(60, 120, 180, 240).forEach { minutes ->
                    FilterChip(
                        selected = dailyLimit == minutes,
                        onClick = { viewModel.setDailyLimit(minutes) },
                        label = { Text(Format.durationMinutes(minutes.toLong())) }
                    )
                }
            }
            PremiumButton(
                text = "Open screen time", onClick = onOpenFull,
                modifier = Modifier.fillMaxWidth()
            )
            SecondaryButton(
                text = "Done", onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Small people icon row used by Profile links to Children. */
@Composable
internal fun ProfileLinkRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = GuardianBlue, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        if (value.isNotBlank()) {
            Text(
                value, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

