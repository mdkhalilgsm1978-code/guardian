package com.guardian.parental.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
    var showUnlink by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var localMessage by remember { mutableStateOf<String?>(null) }
    // v1.4.0 Part D state.
    val lockPinSet by viewModel.parentLockPinSet.collectAsStateWithLifecycle()
    val lockTimeout by viewModel.parentLockTimeoutMinutes.collectAsStateWithLifecycle()
    val lockBiometric by viewModel.parentLockBiometric.collectAsStateWithLifecycle()
    val retentionDays by viewModel.dataRetentionDays.collectAsStateWithLifecycle()
    val cleanupReport by viewModel.lastCleanupReport.collectAsStateWithLifecycle()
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            tr(lang, "nav_profile", "Profile", "প্রোফাইল"),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold
        )
        StatusMessageCard(viewModel)
        if (localMessage != null) {
            SectionCard { Text(localMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }

        // Profile header.
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GAvatar(sessionName, sizeDp = 60)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(sessionName ?: "Parent", fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium)
                    Text(sessionEmail ?: "Not signed in",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    GPill(
                        if (sessionEmail.isNullOrBlank()) "SIGNED OUT" else "PARENT ACCOUNT",
                        if (sessionEmail.isNullOrBlank()) GuardianColors.Warning
                        else GuardianColors.Success
                    )
                }
            }
        }

        SettingsSection(tr(lang, "settings_account", "Account", "অ্যাকাউন্ট"), Icons.Outlined.AccountCircle) {
            Text(sessionName ?: "Parent", fontWeight = FontWeight.SemiBold)
            Text(sessionEmail ?: "Not signed in", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Send email verification",
                onClick = { viewModel.sendVerificationEmail() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Change password: use Forgot password on the login screen " +
                    "(email link with Firebase, or local reset).",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = phoneDraft,
                onValueChange = { phoneDraft = it.filter { c -> c.isDigit() || c == '+' || c == ' ' } },
                label = { Text("My phone number (for \"Call me\")") },
                leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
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

        SettingsSection(tr(lang, "device", "Device", "ডিভাইস"), Icons.Outlined.Devices) {
            Text(
                "${paired.size} paired device(s)" +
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
            SettingsLink(tr(lang, "connected_devices", "Connected devices", "সংযুক্ত ডিভাইস")) {
                navigate(Routes.DEVICES)
            }
            SettingsLink(tr(lang, "pair_new_device", "Pair new device", "নতুন ডিভাইস পেয়ার করুন")) {
                navigate(Routes.PAIR)
            }
            SettingsLink("Device overview") { navigate(Routes.DEVICE_OVERVIEW) }
            if (active != null) {
                TextButton(onClick = { showUnlink = true }) {
                    Text("Unlink ${active.deviceName}", color = GuardianColors.Danger)
                }
            }
        }

        SettingsSection(tr(lang, "app_settings", "App", "অ্যাপ"), Icons.Outlined.Smartphone) {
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
                                    "light" -> Icons.Outlined.LightMode
                                    "dark" -> Icons.Outlined.DarkMode
                                    else -> Icons.Outlined.BrightnessAuto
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
                Icon(Icons.Outlined.Language, contentDescription = null, tint = GuardianBlue)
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
                subtitle = "Guardian safety alerts on this phone",
                checked = notifications,
                onCheckedChange = { viewModel.setNotifications(it) }
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.VolumeUp, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    SettingToggleRow(
                        title = tr(lang, "settings_sound", "Sound", "শব্দ"),
                        subtitle = "Play a sound for Guardian alerts",
                        checked = sound,
                        onCheckedChange = { viewModel.setSoundEnabled(it) }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Vibration, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    SettingToggleRow(
                        title = tr(lang, "settings_vibration", "Vibration", "ভাইব্রেশন"),
                        subtitle = "Vibrate for Guardian alerts",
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

        SettingsSection(tr(lang, "settings_privacy", "Privacy", "গোপনীয়তা"), Icons.Outlined.Lock) {
            SettingToggleRow(
                title = "Location sharing (this phone)",
                subtitle = "Off means no location is shared from this phone",
                checked = locationSharing,
                onCheckedChange = { viewModel.setLocationSharing(it) }
            )
            SettingToggleRow(
                title = "Cloud synchronization",
                subtitle = "Pause optional cloud sync; local features keep working",
                checked = cloudSync,
                onCheckedChange = { viewModel.setCloudSync(it) }
            )
            Spacer(Modifier.height(8.dp))
            Text("Auto-delete old data", fontWeight = FontWeight.SemiBold)
            Text(
                "Location history, Folder files (screenshots/photos/videos/" +
                    "voice/gallery) and alerts older than this are deleted " +
                    "automatically on both phones. Messages are never " +
                    "auto-deleted, but very old voice-message audio (a " +
                    "Folder file) can expire.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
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
            if (cleanupReport != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    cleanupReport!!,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Run cleanup now",
                onClick = { viewModel.runCleanupNow() },
                modifier = Modifier.fillMaxWidth()
            )
            SettingsLink("Location & safe zones") { navigate(Routes.LOCATION) }
            SettingsLink("Screen sharing") { navigate(Routes.SCREEN_SHARE) }
            SettingsLink("Child gallery") { navigate(Routes.GALLERY) }
            SettingsLink("Shared files") { navigate(Routes.FILES) }
            SettingsLink("Connection & sync") { navigate(Routes.CONNECTION) }
            SettingsLink(tr(lang, "privacy_policy", "Privacy policy", "গোপনীয়তা নীতি")) {
                navigate(Routes.PRIVACY)
            }
            SettingsLink(tr(lang, "terms", "Terms of service", "সেবার শর্তাবলী")) {
                navigate(Routes.TERMS)
            }
        }

        SettingsSection(tr(lang, "settings_security", "Security", "নিরাপত্তা"), Icons.Outlined.Shield) {
            SettingToggleRow(
                title = "Biometric login",
                subtitle = "Use fingerprint/face to unlock Guardian and the vault",
                checked = biometric,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        val activity = context as? FragmentActivity
                        if (activity == null || !BiometricHelper.isAvailable(activity)) {
                            localMessage = "Biometrics are not available or not enrolled on this device."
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
                if (lockPinSet == true) {
                    "On — Guardian Parent asks for this PIN when the app " +
                        "opens and after the background time below. This " +
                        "PIN is separate from the vault PIN and from the " +
                        "child disconnect code."
                } else {
                    "Off — set a PIN so Guardian Parent locks when the " +
                        "app opens. Separate from the vault PIN and the " +
                        "child disconnect code. Child mode is unaffected."
                },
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
                    text = "Remove app-lock PIN (needs current PIN above)",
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
                    subtitle = "Fingerprint/face can unlock instead of the PIN",
                    checked = lockBiometric,
                    onCheckedChange = { viewModel.setParentLockBiometric(it) }
                )
                Text(
                    "Forgot the PIN? On the lock screen, tap Forgot PIN " +
                        "and enter your account password to set a new one.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            SettingsLink("Personal vault (PIN & files)") { navigate(Routes.VAULT) }
            Text(
                "Active session: ${sessionEmail ?: "none"} on this device. " +
                    "Revoking a paired device ends its access immediately.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                viewModel.firebaseStatus,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }

        SettingsSection(tr(lang, "support", "Support", "সহায়তা"), Icons.Outlined.HelpOutline) {
            FaqItem(
                "Why is a command still Pending?",
                "A command stays Pending until the child device confirms it. If the " +
                    "child phone is offline or remote features are paused there, it " +
                    "applies at the next sync. Guardian never marks a command " +
                    "completed before the child device confirms."
            )
            FaqItem(
                "Can my child turn sharing off?",
                "Yes. Location, gallery, screen share, calls and captures are " +
                    "controlled by visible toggles and Android permissions on the " +
                    "child device. Nothing is hidden or disguised."
            )
            FaqItem(
                "Why does screen time say Unavailable?",
                "Guardian only shows real data. Grant Usage access on this phone, " +
                    "or open Guardian Child once so usage can sync, and the numbers " +
                    "will appear. Nothing is estimated."
            )
            FaqItem(
                "How do rewards work?",
                "Award points from Home → More Tools → Rewards. When your child " +
                    "requests extra minutes, approve or decline the request there."
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = GuardianBlue,
                    modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("About Guardian", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Guardian Parent version ${viewModel.appVersionName} • " +
                            "Parental safety, with consent.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        SettingsSection("Updates", Icons.Outlined.Info) {
            Text(
                "Guardian ${viewModel.appVersionName} installed" +
                    (updateInfo?.let { " • latest release ${it.tag}" } ?: "") +
                    ". Updates come from the official GitHub releases; " +
                    "installing Guardian.apk over this app keeps your " +
                    "data and pairing.",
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
            icon = Icons.Outlined.SwapHoriz
        )
        Spacer(Modifier.height(16.dp))
    }

    if (showUnlink && active != null) {
        ConfirmationDialog(
            title = "Unlink device?",
            message = "${active.deviceName} will be removed from Guardian Parent. " +
                "You can pair it again later with a new code.",
            confirmText = "Unlink",
            onConfirm = {
                viewModel.unlinkDevice(active)
                showUnlink = false
            },
            onDismiss = { showUnlink = false }
        )
    }
    if (showSwitchMode) {
        ConfirmationDialog(
            title = "Switch mode?",
            message = "This phone will go back to the mode chooser. Your account and data stay on this device.",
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
            message = "You will need your password (or biometrics, if enabled) to sign in again. Local data stays on this device.",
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

@Composable
private fun SettingsLink(title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Icon(Icons.Outlined.ChevronRight, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FaqItem(question: String, answer: String) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(question, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            Spacer(Modifier.height(6.dp))
            Text(answer, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}
