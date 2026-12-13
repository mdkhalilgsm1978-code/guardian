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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.SettingToggleRow
import com.guardian.core.security.BiometricHelper
import com.guardian.parental.viewmodel.ParentViewModel

@Composable
fun SettingsScreen(viewModel: ParentViewModel, navigate: (String) -> Unit, onLoggedOut: () -> Unit) {
    val context = LocalContext.current
    val sessionEmail by viewModel.sessionEmail.collectAsStateWithLifecycle()
    val sessionName by viewModel.sessionName.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val biometric by viewModel.biometricEnabled.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val notifications by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val locationSharing by viewModel.locationSharingEnabled.collectAsStateWithLifecycle()
    val cloudSync by viewModel.cloudSyncEnabled.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    var showLogout by remember { mutableStateOf(false) }
    var showSwitchMode by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var localMessage by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (statusMessage != null) {
            SectionCard { Text(statusMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (localMessage != null) {
            SectionCard { Text(localMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }

        SettingsSection("Account") {
            Text(sessionName ?: "Parent", fontWeight = FontWeight.SemiBold)
            Text(sessionEmail ?: "Not signed in", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Send email verification",
                onClick = { viewModel.sendVerificationEmail() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Change password: use Forgot password on the login screen (email link with Firebase, or local reset).",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }

        SettingsSection("Devices") {
            Text(
                "${devices.count { it.paired && !it.revoked }} paired device(s)",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SettingsLink("Connected devices") { navigate(Routes.DEVICES) }
            SettingsLink("Pair new device") { navigate(Routes.PAIR) }
        }

        SettingsSection("Privacy") {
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
            SettingsLink("Location settings & retention") { navigate(Routes.LOCATION) }
            SettingsLink("Screen sharing") { navigate(Routes.SCREEN_SHARE) }
            SettingsLink("Child gallery") { navigate(Routes.GALLERY) }
            SettingsLink("Shared files") { navigate(Routes.FILES) }
            SettingsLink("Connection & sync") { navigate(Routes.CONNECTION) }
        }

        SettingsSection("App") {
            SettingToggleRow(
                title = "Dark mode",
                subtitle = "Premium dark dashboard (light mode also supported)",
                checked = darkMode,
                onCheckedChange = { viewModel.setDarkMode(it) }
            )
            SettingToggleRow(
                title = "Notifications",
                subtitle = "Guardian safety alerts on this phone",
                checked = notifications,
                onCheckedChange = { viewModel.setNotifications(it) }
            )
            SecondaryButton(
                text = "Send test notification",
                onClick = { viewModel.showTestNotification() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    text = if (language == "en") "English ✓" else "English",
                    onClick = { viewModel.setLanguage("en") },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = if (language == "bn") "বাংলা ✓" else "বাংলা",
                    onClick = { viewModel.setLanguage("bn") },
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                "Language preference is saved; full Bangla translation is in progress.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            SettingsLink("Privacy policy") { navigate(Routes.PRIVACY) }
            SettingsLink("Terms of service") { navigate(Routes.TERMS) }
            Text(
                "Guardian Parent version 1.2.0",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }

        SettingsSection("Security") {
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

        SecondaryButton(
            text = "Switch mode (Parent / Child)",
            onClick = { showSwitchMode = true },
            modifier = Modifier.fillMaxWidth()
        )
        PremiumButton(
            text = "Log out",
            onClick = { showLogout = true },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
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
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = GuardianColors.SecondaryAccent
        )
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
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
