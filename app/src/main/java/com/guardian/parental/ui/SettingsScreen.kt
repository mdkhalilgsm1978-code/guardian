package com.guardian.parental.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.logic.Format
import com.guardian.core.security.BiometricHelper
import com.guardian.parental.viewmodel.ParentViewModel
import kotlinx.coroutines.launch

/**
 * Profile (Profile design): header card, then ACCOUNT / SECURITY / FAMILY /
 * PREFERENCES / UPDATES / HELP & LEGAL / DANGER ZONE groups. Extra real
 * settings (language, sound, vibration, sync, retention, switch mode…)
 * stay reachable inside the same groups, expanding in place.
 */
@Composable
fun SettingsScreen(viewModel: ParentViewModel, navigate: (String) -> Unit, onLoggedOut: () -> Unit) {
    val sn = snPalette()
    val context = LocalContext.current
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val sessionEmail by viewModel.sessionEmail.collectAsStateWithLifecycle()
    val sessionName by viewModel.sessionName.collectAsStateWithLifecycle()
    val parentPhoto by viewModel.parentProfilePhoto.collectAsStateWithLifecycle()
    val parentPhone by viewModel.parentPhone.collectAsStateWithLifecycle()
    val emailVerified by viewModel.emailVerified.collectAsStateWithLifecycle()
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
    var showLogout by remember { mutableStateOf(false) }
    var showSwitchMode by remember { mutableStateOf(false) }
    var showInviteInfo by remember { mutableStateOf(false) }
    var showDeleteInfo by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showPasswordReset by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var localMessage by remember { mutableStateOf<String?>(null) }
    val lockPinSet by viewModel.parentLockPinSet.collectAsStateWithLifecycle()
    val lockTimeout by viewModel.parentLockTimeoutMinutes.collectAsStateWithLifecycle()
    val lockBiometric by viewModel.parentLockBiometric.collectAsStateWithLifecycle()
    val retentionDays by viewModel.dataRetentionDays.collectAsStateWithLifecycle()
    val updateInfo by viewModel.updateInfo.collectAsStateWithLifecycle()
    val updateAvailable by viewModel.updateAvailable.collectAsStateWithLifecycle()
    var currentPinDraft by remember { mutableStateOf("") }
    var newPinDraft by remember { mutableStateOf("") }
    var confirmPinDraft by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<String?>(null) }

    val paired = devices.filter { it.paired && !it.revoked }
    val active = paired.firstOrNull { it.deviceId == activeId } ?: paired.firstOrNull()
    val normalizedTheme = themeMode.lowercase()
    val themeLabel = when (normalizedTheme) {
        "light" -> "Light"
        "dark" -> "Dark"
        else -> "System"
    }
    fun toggle(key: String) {
        expanded = if (expanded == key) null else key
    }

    SnScreen(gap = 16, bottomPadding = 16) {
        Text(
            tr(lang, "nav_profile", "Profile", "প্রোফাইল"),
            color = sn.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold
        )
        SfStatusMessage(viewModel)
        if (localMessage != null) {
            SnCard(padding = 14) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        localMessage!!, Modifier.weight(1f), color = sn.ink,
                        fontSize = 14.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Dismiss", color = sn.deep, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { localMessage = null }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Profile header card.
        SnCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SfAvatar(
                    sessionName ?: "Parent", parentPhoto, size = 64,
                    bg = sn.primary, fg = sn.onPrimary, fontSize = 26
                )
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        sessionName?.takeIf { it.isNotBlank() } ?: "Parent",
                        color = sn.ink, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        sessionEmail?.takeIf { it.isNotBlank() } ?: "Signed out",
                        color = sn.muted, fontSize = 13.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    when (emailVerified) {
                        true -> SfPill(
                            "Email verified", sfGreenBg(sn), sfGreenFg(sn),
                            sfGreenDot(sn), height = 24
                        )
                        false -> SfPill(
                            "Email not verified", sfAmberBg(sn), sfAmberFg(sn),
                            height = 24
                        )
                        null -> Unit
                    }
                }
                SnMintButton(
                    "Edit", { navigate(Routes.EDIT_PROFILE) }, height = 44
                )
            }
        }

        // ACCOUNT
        SfGroup("ACCOUNT") {
            SfRow(
                Icons.Rounded.Person, "Edit profile", "Name, photo"
            ) { navigate(Routes.EDIT_PROFILE) }
            SfDivider()
            SfRow(
                Icons.Rounded.Phone, "Phone number",
                parentPhone?.takeIf { it.isNotBlank() } ?: "Add"
            ) { navigate(Routes.EDIT_PROFILE) }
            SfDivider()
            SfRow(Icons.Rounded.Lock, "Change password") {
                showPasswordReset = true
            }
            if (emailVerified == false) {
                SfDivider()
                SfRow(Icons.Rounded.AccountCircle, "Verify email", "Send link") {
                    viewModel.sendVerificationEmail()
                }
                SfDivider()
                SfRow(Icons.Rounded.Refresh, "Refresh verification") {
                    viewModel.refreshEmailVerification()
                }
            }
        }

        // SECURITY
        SfGroup("SECURITY") {
            SfRow(
                Icons.Rounded.Shield, "Biometric login",
                showChevron = false,
                trailing = {
                    SnSwitch(checked = biometric, onCheckedChange = { enabled ->
                        if (enabled) {
                            val activity = context as? FragmentActivity
                            if (activity == null ||
                                !BiometricHelper.isAvailable(activity)
                            ) {
                                localMessage = "Biometrics unavailable"
                            } else {
                                BiometricHelper.authenticate(
                                    activity, "Enable biometric login",
                                    "Confirm it is you",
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
                    })
                }
            )
            SfDivider()
            SfRow(
                Icons.Rounded.Lock, "App-lock PIN",
                if (lockPinSet == true) "On" else "Off"
            ) { toggle("pin") }
            if (expanded == "pin") {
                Column(
                    Modifier.padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (lockPinSet == true) {
                        SfField(
                            label = "Current PIN",
                            value = currentPinDraft,
                            onValueChange = {
                                currentPinDraft = it.filter { c -> c.isDigit() }.take(8)
                            },
                            keyboardType = KeyboardType.NumberPassword,
                            password = true
                        )
                    }
                    SfField(
                        label = if (lockPinSet == true) {
                            "New PIN (4-8 digits)"
                        } else {
                            "PIN (4-8 digits)"
                        },
                        value = newPinDraft,
                        onValueChange = {
                            newPinDraft = it.filter { c -> c.isDigit() }.take(8)
                        },
                        keyboardType = KeyboardType.NumberPassword,
                        password = true
                    )
                    SfField(
                        label = "Confirm PIN",
                        value = confirmPinDraft,
                        onValueChange = {
                            confirmPinDraft = it.filter { c -> c.isDigit() }.take(8)
                        },
                        keyboardType = KeyboardType.NumberPassword,
                        password = true
                    )
                    SnPrimaryButton(
                        if (lockPinSet == true) "Change app-lock PIN"
                        else "Set app-lock PIN",
                        {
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
                        Modifier.fillMaxWidth(), height = 48
                    )
                    if (lockPinSet == true) {
                        SnMintButton(
                            "Remove app-lock PIN",
                            {
                                viewModel.setParentLockPin(
                                    currentPinDraft, null
                                ) { _, text ->
                                    localMessage = text
                                    currentPinDraft = ""
                                }
                            },
                            Modifier.fillMaxWidth(), height = 48, soft = true
                        )
                        Text(
                            "Re-lock after background", color = sn.ink,
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                0 to "Immediately", 1 to "1 min", 2 to "2 min",
                                5 to "5 min", 15 to "15 min", -1 to "Never"
                            ).forEach { (minutes, label) ->
                                SnChip(label, lockTimeout == minutes) {
                                    viewModel.setParentLockTimeout(minutes)
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Biometric unlock", Modifier.weight(1f),
                                color = sn.ink, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            SnSwitch(
                                checked = lockBiometric,
                                onCheckedChange = {
                                    viewModel.setParentLockBiometric(it)
                                }
                            )
                        }
                    }
                }
            }
        }

        // FAMILY
        SfGroup("FAMILY") {
            SfRow(Icons.Rounded.People, "Children", "${paired.size}") {
                navigate(Routes.CHILDREN)
            }
            SfDivider()
            SfRow(Icons.Rounded.Refresh, "Pairing codes") {
                navigate(Routes.PAIR)
            }
            SfDivider()
            SfRow(Icons.Rounded.People, "Invite co-parent") {
                showInviteInfo = true
            }
            SfDivider()
            SfRow(Icons.Rounded.History, "Activity log") {
                navigate(Routes.ACTIVITY)
            }
            SfDivider()
            SfRow(
                Icons.Rounded.Devices, "Devices",
                active?.let {
                    "${paired.size} · ${if (isDeviceOnline(it)) "online" else "offline"}"
                } ?: "${paired.size}"
            ) { navigate(Routes.DEVICES) }
            if (active != null) {
                Text(
                    "Last sync ${Format.relativeTime(active.lastSyncMillis, System.currentTimeMillis())}",
                    color = sn.muted, fontSize = 12.sp,
                    modifier = Modifier.padding(start = 48.dp, bottom = 10.dp)
                )
            }
        }

        // PREFERENCES
        SfGroup("PREFERENCES") {
            SfRow(
                Icons.Rounded.Notifications,
                tr(lang, "nav_notifications", "Notifications", "নোটিফিকেশন"),
                showChevron = false,
                trailing = {
                    SnSwitch(
                        checked = notifications,
                        onCheckedChange = { viewModel.setNotifications(it) }
                    )
                }
            )
            SfDivider()
            SfRow(
                when (normalizedTheme) {
                    "light" -> Icons.Rounded.LightMode
                    "dark" -> Icons.Rounded.DarkMode
                    else -> Icons.Rounded.BrightnessAuto
                },
                tr(lang, "settings_theme", "Theme", "থিম"), themeLabel
            ) { toggle("theme") }
            if (expanded == "theme") {
                Row(
                    Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "light" to tr(lang, "settings_theme_light", "Light", "লাইট"),
                        "dark" to tr(lang, "settings_theme_dark", "Dark", "ডার্ক"),
                        "system" to tr(lang, "settings_theme_system", "System", "সিস্টেম")
                    ).forEach { (value, label) ->
                        SnChip(label, normalizedTheme == value) {
                            viewModel.setThemeMode(value)
                        }
                    }
                }
            }
            SfDivider()
            SfRow(
                Icons.Rounded.Language,
                tr(lang, "settings_language", "Language", "ভাষা"),
                if (lang == "bn") "বাংলা" else "English"
            ) { toggle("language") }
            if (expanded == "language") {
                Row(
                    Modifier.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SnChip("English", lang == "en") { viewModel.setLanguage("en") }
                    SnChip("বাংলা", lang == "bn") { viewModel.setLanguage("bn") }
                }
            }
            SfDivider()
            SfToggleRow(
                Icons.Rounded.VolumeUp,
                tr(lang, "settings_sound", "Sound", "শব্দ"), sound
            ) { viewModel.setSoundEnabled(it) }
            SfDivider()
            SfToggleRow(
                Icons.Rounded.Vibration,
                tr(lang, "settings_vibration", "Vibration", "ভাইব্রেশন"), vibration
            ) { viewModel.setVibrationEnabled(it) }
            SfDivider()
            SfToggleRow(
                Icons.Rounded.LocationOn, "Location sharing", locationSharing
            ) { viewModel.setLocationSharing(it) }
            SfDivider()
            SfToggleRow(Icons.Rounded.Sync, "Cloud sync", cloudSync) {
                viewModel.setCloudSync(it)
            }
            SfDivider()
            SfRow(Icons.Rounded.Sync, "Sync now") { viewModel.syncNow() }
            SfDivider()
            SfRow(Icons.Rounded.Notifications, "Send test notification") {
                viewModel.showTestNotification()
            }
            SfDivider()
            SfRow(
                Icons.Rounded.Delete, "Auto-delete old data",
                when (retentionDays) {
                    -1 -> "Never"
                    else -> "$retentionDays days"
                }
            ) { toggle("retention") }
            if (expanded == "retention") {
                Column(
                    Modifier.padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(7 to "7 days", 30 to "30 days", 90 to "90 days", -1 to "Never")
                            .forEach { (days, label) ->
                                SnChip(label, retentionDays == days) {
                                    viewModel.setDataRetention(days)
                                }
                            }
                    }
                    SnMintButton(
                        "Run cleanup now", { viewModel.runCleanupNow() },
                        Modifier.fillMaxWidth(), height = 48
                    )
                }
            }
            SfDivider()
            SfRow(Icons.Rounded.SwapHoriz, "Switch mode (Parent / Child)") {
                showSwitchMode = true
            }
        }

        // UPDATES
        SfGroup("UPDATES") {
            SfRow(
                Icons.Rounded.SystemUpdate, "Check for updates",
                when {
                    updateAvailable -> "Update available"
                    updateInfo != null -> "v${viewModel.appVersionName}"
                    else -> "v${viewModel.appVersionName}"
                }
            ) { navigate(Routes.APP_UPDATE) }
            SfDivider()
            SfRow(Icons.Rounded.Description, "Release notes") {
                navigate(Routes.APP_UPDATE)
            }
        }

        // HELP & LEGAL
        SfGroup("HELP & LEGAL") {
            SfRow(Icons.Rounded.HelpOutline, "Help center") { showHelp = true }
            SfDivider()
            SfRow(
                Icons.Rounded.Description,
                tr(lang, "privacy_policy", "Privacy policy", "গোপনীয়তা নীতি")
            ) { navigate(Routes.PRIVACY) }
            SfDivider()
            SfRow(
                Icons.Rounded.Description,
                tr(lang, "terms", "Terms of service", "সেবার শর্তাবলী")
            ) { navigate(Routes.TERMS) }
        }

        // DANGER ZONE
        SfGroup("DANGER ZONE", danger = true) {
            SfRow(
                Icons.AutoMirrored.Rounded.Logout,
                tr(lang, "settings_sign_out", "Sign out", "সাইন আউট"),
                danger = true
            ) { showLogout = true }
            SfDivider()
            SfRow(Icons.Rounded.Delete, "Delete account", danger = true) {
                showDeleteInfo = true
            }
        }

        Text(
            "Safenest · version ${viewModel.appVersionName}",
            color = sn.muted, fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (showSwitchMode) {
        ConfirmationDialog(
            title = "Switch mode?",
            message = "Switch this phone between Parent and Child mode?",
            confirmText = "Switch mode",
            onConfirm = {
                showSwitchMode = false
                scope.launch { viewModel.repository.preferences.setAppMode(null) }
            },
            onDismiss = { showSwitchMode = false }
        )
    }
    if (showLogout) {
        // SheetSignOut design.
        ConfirmSheet(
            title = "Sign out?",
            message = "You will need to log in again to see your child's " +
                "activity. Rules you set stay active on their phone.",
            confirmText = "Sign out",
            danger = false,
            onConfirm = {
                showLogout = false
                viewModel.logout(onLoggedOut)
            },
            onDismiss = { showLogout = false },
            icon = Icons.AutoMirrored.Rounded.Logout
        )
    }
    if (showPasswordReset) {
        ConfirmSheet(
            title = "Change password?",
            message = if (!sessionEmail.isNullOrBlank()) {
                "We will email a password reset link to $sessionEmail."
            } else {
                "Sign in first, then request a password reset link."
            },
            confirmText = "Email reset link",
            onConfirm = {
                showPasswordReset = false
                if (!sessionEmail.isNullOrBlank()) {
                    viewModel.forgotPassword(sessionEmail!!)
                    localMessage = "Password reset email sent."
                }
            },
            onDismiss = { showPasswordReset = false },
            icon = Icons.Rounded.Lock
        )
    }
    if (showInviteInfo) {
        SfInfoSheet(
            title = "Co-parent invites",
            body = "Co-parent accounts are not available yet. For now, rules " +
                "and alerts stay on this parent account.",
            onDismiss = { showInviteInfo = false }
        )
    }
    if (showDeleteInfo) {
        SfSheet(
            icon = Icons.Rounded.Delete, iconBg = sfRoseBg(sn), iconFg = sfRoseFg(sn),
            title = "Delete account",
            body = "Deleting your account is not available in the app yet. " +
                "Sign out to stop using Safenest on this phone; rules on " +
                "your child's phone stay active until you unpair it.",
            onDismiss = { showDeleteInfo = false }
        ) {
            Spacer(Modifier.height(4.dp))
            SnPrimaryButton(
                "Got it", { showDeleteInfo = false }, Modifier.fillMaxWidth()
            )
        }
    }
    if (showHelp) {
        SfSheet(
            icon = Icons.Rounded.HelpOutline, iconBg = sn.mint, iconFg = sn.deep,
            title = "Help center",
            body = "Pair a child device from Devices, choose rules together, " +
                "and check Activity log to see every request. Your child " +
                "sees all rules and chooses Allow or Not now when you ask " +
                "them to share something.",
            onDismiss = { showHelp = false }
        ) {
            Spacer(Modifier.height(4.dp))
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SnPrimaryButton("Open devices", {
                    showHelp = false
                    navigate(Routes.DEVICES)
                }, Modifier.fillMaxWidth())
                SnMintButton(
                    "Close", { showHelp = false },
                    Modifier.fillMaxWidth(), soft = true
                )
            }
        }
    }
}

@Composable
private fun SfToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    SfRow(
        icon, label, showChevron = false,
        trailing = {
            SnSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    )
}
