package com.guardian.parental.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SystemUpdate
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.device.ChecklistKeys
import com.guardian.core.security.BiometricHelper
import com.guardian.core.update.UpdateChecker
import com.guardian.parental.viewmodel.ParentViewModel

/**
 * Parent app-lock screen (v1.4.0): PIN entry, biometric unlock when
 * enabled + available, and "Forgot PIN" = account password check, then
 * a new PIN. Shown over the whole parent UI by ParentApp.
 */
@Composable
fun ParentLockScreen(viewModel: ParentViewModel, onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val biometricAllowed by viewModel.parentLockBiometric.collectAsStateWithLifecycle()
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var forgotMode by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val activity = context as? FragmentActivity
    val biometricAvailable = biometricAllowed && activity != null &&
        BiometricHelper.isAvailable(activity)

    fun tryBiometric() {
        val act = activity ?: return
        BiometricHelper.authenticate(
            act, "Unlock Safenest", "Confirm it is you",
            onSuccess = { onUnlocked() },
            onError = { message = it }
        )
    }

    // Offer biometrics straight away when available.
    LaunchedEffect(biometricAvailable) {
        if (biometricAvailable) tryBiometric()
    }

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GuardianLogo(sizeDp = 88)
        Spacer(Modifier.height(16.dp))
        Icon(
            Icons.Rounded.Lock, contentDescription = null,
            tint = GuardianColors.Primary, modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Safenest is locked",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text("Enter PIN", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        if (!forgotMode) {
            OutlinedTextField(
                shape = RoundedCornerShape(18.dp),
                value = pin,
                onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) },
                label = { Text("App-lock PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            PremiumButton(
                text = "Unlock",
                onClick = {
                    viewModel.verifyParentLockPin(pin) { ok ->
                        if (ok) {
                            pin = ""
                            onUnlocked()
                        } else {
                            message = "Wrong PIN"
                            pin = ""
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Lock
            )
            if (biometricAvailable) {
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Use fingerprint / face",
                    onClick = { tryBiometric() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { forgotMode = true; message = null }) {
                Text("Forgot PIN?")
            }
        } else {
            Text("Account password + new PIN", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                shape = RoundedCornerShape(18.dp),
                value = password,
                onValueChange = { password = it },
                label = { Text("Account password") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                shape = RoundedCornerShape(18.dp),
                value = newPin,
                onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(8) },
                label = { Text("New PIN (4-8 digits)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            PremiumButton(
                text = if (busy) "Checking…" else "Reset PIN and unlock",
                onClick = {
                    busy = true
                    viewModel.resetParentLockPinWithPassword(password, newPin) { ok, text ->
                        busy = false
                        message = text
                        if (ok) {
                            password = ""
                            newPin = ""
                            onUnlocked()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { forgotMode = false; message = null }) {
                Text("Back to PIN entry")
            }
        }
        if (message != null) {
            Spacer(Modifier.height(12.dp))
            SectionCard { Text(message!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** Opens the Guardian.apk asset (or release page) in the browser. */
fun openUpdateDownload(context: android.content.Context, viewModel: ParentViewModel) {
    val info = viewModel.updateInfo.value
    val url = info?.apkUrl?.takeIf { it.isNotBlank() }
        ?: info?.releaseUrl?.takeIf { it.isNotBlank() }
        ?: UpdateChecker.RELEASES_PAGE
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (e: Exception) {
        // No browser: the Settings update row shows the releases URL.
    }
}

/** Home banner shown only when a newer, non-dismissed release exists. */
@Composable
fun UpdateBanner(viewModel: ParentViewModel, onOpenUpdate: (() -> Unit)? = null) {
    val context = LocalContext.current
    val available by viewModel.updateAvailable.collectAsStateWithLifecycle()
    val info by viewModel.updateInfo.collectAsStateWithLifecycle()
    if (!available || info == null) return
    SectionCard(onClick = onOpenUpdate) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.SystemUpdate, contentDescription = null,
                tint = GuardianColors.Primary, modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Safenest ${info!!.tag} is available",
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Current v${viewModel.appVersionName}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PremiumButton(
                text = "Download update",
                onClick = { openUpdateDownload(context, viewModel) },
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Later",
                onClick = { viewModel.dismissUpdateBanner() },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Read-only checklist ticks for the parent Devices screen. [items] is
 * the map synced from the child phone; missing keys show as not done,
 * and a null map means the child has not synced a checklist yet.
 */
@Composable
fun ChecklistTicks(items: Map<String, Boolean>?, updatedAtMillis: Long) {
    if (items == null) {
        Text(
            "Setup checklist: unknown",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        return
    }
    val done = ChecklistKeys.ITEMS.count { items[it.first] == true }
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { expanded = !expanded }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Setup checklist: $done of ${ChecklistKeys.ITEMS.size} done" +
                if (updatedAtMillis > 0L) {
                    " • updated " + com.guardian.core.logic.Format.relativeTime(
                        updatedAtMillis, System.currentTimeMillis()
                    )
                } else "",
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Text(
            if (expanded) "Hide" else "Show",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
    if (!expanded) return
    Spacer(Modifier.height(6.dp))
    ChecklistKeys.ITEMS.forEach { (key, title, _) ->
        val ok = items[key] == true
        Row(
            Modifier.fillMaxWidth().padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (ok) Icons.Rounded.CheckCircle
                else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (ok) "Done" else "Not done",
                tint = if (ok) GuardianColors.Success
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (key == ChecklistKeys.BATTERY_OPTIMIZATION && ok &&
                    items[ChecklistKeys.BATTERY_OPTIMIZATION_CONFIRMED] == true
                ) {
                    "$title (confirmed on child phone)"
                } else {
                    title
                },
                color = if (ok) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
