package com.guardian.parental.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.SettingToggleRow
import com.guardian.core.logic.Format
import com.guardian.core.security.BiometricHelper
import com.guardian.parental.viewmodel.ParentViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(viewModel: ParentViewModel, navigate: (String) -> Unit, onLoggedOut: () -> Unit) {
    val context = LocalContext.current
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val sessionEmail by viewModel.sessionEmail.collectAsStateWithLifecycle()
    val sessionName by viewModel.sessionName.collectAsStateWithLifecycle()
    val parentPhoto by viewModel.parentProfilePhoto.collectAsStateWithLifecycle()
    val emailVerified by viewModel.emailVerified.collectAsStateWithLifecycle()
    var nameDraft by remember(sessionName) { mutableStateOf(sessionName ?: "") }
    var photoDraft by remember(parentPhoto) { mutableStateOf(parentPhoto) }
    val pickProfilePhoto = rememberProfilePhotoPicker { photoDraft = it }
    LaunchedEffect(Unit) { viewModel.refreshEmailVerification() }
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val biometric by viewModel.biometricEnabled.collectAsStateWithLifecycle()
    val notifications by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val sound by viewModel.soundEnabled.collectAsStateWithLifecycle()
    val vibration by viewModel.vibrationEnabled.collectAsStateWithLifecycle()
    val locationSharing by viewModel.locationSharingEnabled.collectAsStateWithLifecycle()
    val cloudSync by viewModel.cloudSyncEnabled.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
    val parentPhone by viewModel.parentPhone.collectAsStateWithLifecycle()
    var phoneDraft by remember(parentPhone) { mutableStateOf(parentPhone ?: "") }
    var showLogout by remember { mutableStateOf(false) }
    var showSwitchMode by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var localMessage by remember { mutableStateOf<String?>(null) }
    // v1.4.0 Part D state.
    val lockPinSet by viewModel.parentLockPinSet.collectAsStateWithLifecycle()
    val lockTimeout by viewModel.parentLockTimeoutMinutes.collectAsStateWithLifecycle()
    val lockBiometric by viewModel.parentLockBiometric.collectAsStateWithLifecycle()
    val retentionDays by viewModel.dataRetentionDays.collectAsStateWithLifecycle()
    val updateInfo by viewModel.updateInfo.collectAsStateWithLifecycle()
    val updateChecking by viewModel.updateChecking.collectAsStateWithLifecycle()
    val updateMessage by viewModel.updateMessage.collectAsStateWithLifecycle()
    val updateAvailable by viewModel.updateAvailable.collectAsStateWithLifecycle()
    var currentPinDraft by remember { mutableStateOf("") }
    var newPinDraft by remember { mutableStateOf("") }
    var confirmPinDraft by remember { mutableStateOf("") }

    val paired = devices.filter { it.paired && !it.revoked }
    val active = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()
    val normalizedTheme = themeMode.lowercase()

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            tr(lang, "nav_profile", "Profile", "প্রোফাইল"),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold
        )
        StatusMessageCard(viewModel)
        if (localMessage != null) {
            SectionCard {
                Text(
                    localMessage!!,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Profile header.
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(sessionName, parentPhoto, sizeDp = 60)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(sessionName ?: "Parent", fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    GPill(
                        if (sessionEmail.isNullOrBlank()) "SIGNED OUT" else "PARENT",
                        if (sessionEmail.isNullOrBlank()) GuardianColors.Warning
                        else GuardianColors.Success
                    )
                }
            }
        }

        SettingsSection(tr(lang, "settings_account", "Account", "অ্যাকাউন্ট"), Icons.Rounded.AccountCircle) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(nameDraft, photoDraft, sizeDp = 56)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    SecondaryButton(
                        text = "Change photo",
                        onClick = { pickProfilePhoto() },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!photoDraft.isNullOrBlank()) {
                        TextButton(onClick = { photoDraft = null }) {
                            Text("Remove photo")
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it.take(60) },
                label = { Text("My name") },
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            PremiumButton(
                text = "Save profile",
                onClick = { viewModel.saveParentProfile(nameDraft, photoDraft) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            if (!sessionEmail.isNullOrBlank()) {
                Text(sessionEmail!!, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
            }
            when (emailVerified) {
                true -> GPill("EMAIL VERIFIED", GuardianColors.Success)
                false -> {
                    GPill("EMAIL NOT VERIFIED", GuardianColors.Warning)
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(
                        text = "Send email verification",
                        onClick = { viewModel.sendVerificationEmail() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                null -> Text(
                    "Email verification: unknown",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Refresh verification status",
                onClick = { viewModel.refreshEmailVerification() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = phoneDraft,
                onValueChange = { phoneDraft = it.filter { c -> c.isDigit() || c == '+' || c == ' ' } },
                label = { Text("My phone number") },
                leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Save my number",
                onClick = { viewModel.setParentPhone(phoneDraft) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        SettingsSection(tr(lang, "device", "Device", "ডিভাইস"), Icons.Rounded.Devices) {
            Text(
                "${paired.size} device(s)" +
                    (active?.let { " • active: ${it.deviceName}" } ?: ""),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (active != null) {
                Text(
                    "Last sync ${Format.relativeTime(active.lastSyncMillis, System.currentTimeMillis())} • " +
                        if (isDeviceOnline(active)) "online" else "offline",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            SettingToggleRow(
                title = "Sync",
                checked = cloudSync,
                onCheckedChange = { viewModel.setCloudSync(it) }
            )
            SecondaryButton(
                text = "Sync now",
                onClick = { viewModel.syncNow() },
                modifier = Modifier.fillMaxWidth()
            )
        }

        SettingsSection(tr(lang, "app_settings", "App", "অ্যাপ"), Icons.Rounded.Smartphone) {
            Text(tr(lang, "settings_theme", "Theme", "থিম"), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "light" to tr(lang, "settings_theme_light", "Light", "লাইট"),
                    "dark" to tr(lang, "settings_theme_dark", "Dark", "ডার্ক"),
                    "system" to tr(lang, "settings_theme_system", "System", "সিস্টেম")
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = normalizedTheme == value,
                        onClick = { viewModel.setThemeMode(value) },
                        label = { Text(label) },
                        leadingIcon = {
                            Icon(
                                when (value) {
                                    "light" -> Icons.Rounded.LightMode
                                    "dark" -> Icons.Rounded.DarkMode
                                    else -> Icons.Rounded.BrightnessAuto
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = GuardianBlue)
                Spacer(Modifier.width(10.dp))
                Text(tr(lang, "settings_language", "Language", "ভাষা"), fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = lang == "en",
                    onClick = { viewModel.setLanguage("en") },
                    label = { Text("English") }
                )
                FilterChip(
                    selected = lang == "bn",
                    onClick = { viewModel.setLanguage("bn") },
                    label = { Text("বাংলা") }
                )
            }
            Spacer(Modifier.height(6.dp))
            SettingToggleRow(
                title = tr(lang, "nav_notifications", "Notifications", "নোটিফিকেশন"),
                checked = notifications,
                onCheckedChange = { viewModel.setNotifications(it) }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    SettingToggleRow(
                        title = tr(lang, "settings_sound", "Sound", "শব্দ"),
                        checked = sound,
                        onCheckedChange = { viewModel.setSoundEnabled(it) }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Vibration, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    SettingToggleRow(
                        title = tr(lang, "settings_vibration", "Vibration", "ভাইব্রেশন"),
                        checked = vibration,
                        onCheckedChange = { viewModel.setVibrationEnabled(it) }
                    )
                }
            }
            SecondaryButton(
                text = "Send test notification",
                onClick = { viewModel.showTestNotification() },
                modifier = Modifier.fillMaxWidth()
            )
        }

        SettingsSection(tr(lang, "settings_privacy", "Privacy", "গোপনীয়তা"), Icons.Rounded.Lock) {
            Text("Auto-delete old data", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7 to "7 days", 30 to "30 days", 90 to "90 days", -1 to "Never")
                    .forEach { (days, label) ->
                        FilterChip(
                            selected = retentionDays == days,
                            onClick = { viewModel.setDataRetention(days) },
                            label = { Text(label) }
                        )
                    }
            }
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Run cleanup now",
                onClick = { viewModel.runCleanupNow() },
                modifier = Modifier.fillMaxWidth()
            )
        }

        SettingsSection(tr(lang, "settings_security", "Security", "নিরাপত্তা"), Icons.Rounded.Shield) {
            SettingToggleRow(
                title = "Biometric login",
                checked = biometric,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        val activity = context as? FragmentActivity
                        if (activity == null || !BiometricHelper.isAvailable(activity)) {
                            localMessage = "Biometrics unavailable"
                        } else {
                            BiometricHelper.authenticate(
                                activity, "Enable biometric login", "Confirm it is you",
                                onSuccess = {
                                    viewModel.setBiometric(true)
                                    localMessage = "Biometric login enabled."
                                },
                                onError = { localMessage = it }
                            )
                        }
                    } else {
                        viewModel.setBiometric(false)
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            Text("App-lock PIN", fontWeight = FontWeight.SemiBold)
            Text(
                if (lockPinSet == true) "On" else "Off",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            if (lockPinSet == true) {
                OutlinedTextField(
                    value = currentPinDraft,
                    onValueChange = {
                        currentPinDraft = it.filter { c -> c.isDigit() }.take(8)
                    },
                    label = { Text("Current PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword
                    ),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(
                value = newPinDraft,
                onValueChange = {
                    newPinDraft = it.filter { c -> c.isDigit() }.take(8)
                },
                label = {
                    Text(if (lockPinSet == true) "New PIN (4-8 digits)"
                    else "PIN (4-8 digits)")
                },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword
                ),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = confirmPinDraft,
                onValueChange = {
                    confirmPinDraft = it.filter { c -> c.isDigit() }.take(8)
                },
                label = { Text("Confirm PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword
                ),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            PremiumButton(
                text = if (lockPinSet == true) "Change app-lock PIN"
                else "Set app-lock PIN",
                onClick = {
                    if (newPinDraft != confirmPinDraft) {
                        localMessage = "PINs do not match. Try again."
                    } else {
                        viewModel.setParentLockPin(
                            currentPinDraft, newPinDraft
                        ) { _, text ->
                            localMessage = text
                            currentPinDraft = ""
                            newPinDraft = ""
                            confirmPinDraft = ""
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (lockPinSet == true) {
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Remove app-lock PIN",
                    onClick = {
                        viewModel.setParentLockPin(currentPinDraft, null) { _, text ->
                            localMessage = text
                            currentPinDraft = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("Re-lock after background", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        0 to "Immediately", 1 to "1 min", 2 to "2 min",
                        5 to "5 min", 15 to "15 min", -1 to "Never"
                    ).forEach { (minutes, label) ->
                        FilterChip(
                            selected = lockTimeout == minutes,
                            onClick = { viewModel.setParentLockTimeout(minutes) },
                            label = { Text(label) }
                        )
                    }
                }
                SettingToggleRow(
                    title = "Biometric unlock",
                    checked = lockBiometric,
                    onCheckedChange = { viewModel.setParentLockBiometric(it) }
                )
            }
        }

        SettingsSection("Updates", Icons.Rounded.Info) {
            Text(
                "Guardian ${viewModel.appVersionName}" +
                    (updateInfo?.let { " • latest ${it.tag}" } ?: ""),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            if (updateMessage != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    updateMessage!!,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = if (updateChecking) "Checking…" else "Check update",
                onClick = { viewModel.checkForUpdate(manual = true) },
                modifier = Modifier.fillMaxWidth()
            )
            if (updateAvailable) {
                Spacer(Modifier.height(8.dp))
                PremiumButton(
                    text = "Download Guardian ${updateInfo?.tag ?: ""}",
                    onClick = { openUpdateDownload(context, viewModel) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        SecondaryButton(
            text = "Switch mode (Parent / Child)",
            onClick = { showSwitchMode = true },
            modifier = Modifier.fillMaxWidth()
        )
        PremiumButton(
            text = tr(lang, "settings_sign_out", "Log out", "লগ আউট"),
            onClick = { showLogout = true },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Rounded.SwapHoriz
        )
        SecondaryButton(
            text = tr(lang, "privacy_policy", "Privacy policy", "গোপনীয়তা নীতি"),
            onClick = { navigate(Routes.PRIVACY) },
            modifier = Modifier.fillMaxWidth()
        )
        SecondaryButton(
            text = tr(lang, "terms", "Terms of service", "সেবার শর্তাবলী"),
            onClick = { navigate(Routes.TERMS) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
    }

    if (showSwitchMode) {
        ConfirmationDialog(
            title = "Switch mode?",
            message = "Switch mode?",
            confirmText = "Switch mode",
            onConfirm = {
                showSwitchMode = false
                scope.launch { viewModel.repository.preferences.setAppMode(null) }
            },
            onDismiss = { showSwitchMode = false }
        )
    }
    if (showLogout) {
        ConfirmationDialog(
            title = "Log out?",
            message = "Log out?",
            confirmText = "Log out",
            onConfirm = {
                showLogout = false
                viewModel.logout(onLoggedOut)
            },
            onDismiss = { showLogout = false }
        )
    }
}

@Composable
private fun SettingsSection(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = GuardianBlue, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = GuardianBlue
            )
        }
        SectionCard { content() }
    }
}

