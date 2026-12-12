package com.guardian.parental.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.ErrorState
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.security.BiometricHelper
import com.guardian.parental.viewmodel.ParentViewModel

@Composable
private fun AuthHeader(subtitle: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        GuardianLogo(sizeDp = 88)
        Spacer(Modifier.height(16.dp))
        Text("GUARDIAN", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun LoginScreen(
    viewModel: ParentViewModel,
    onLoggedIn: () -> Unit,
    onRegister: () -> Unit,
    onForgot: () -> Unit
) {
    val context = LocalContext.current
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val authMessage by viewModel.authMessage.collectAsStateWithLifecycle()
    val sessionEmail by viewModel.sessionEmail.collectAsStateWithLifecycle()
    val biometricEnabled by viewModel.biometricEnabled.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        AuthHeader("Parent sign in")
        Spacer(Modifier.height(12.dp))
        if (localError != null) ErrorState(localError!!)
        if (authMessage != null) {
            SectionCard { Text(authMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password"
                    )
                }
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        PremiumButton(
            text = "Log in",
            onClick = { viewModel.login(email, password, onLoggedIn) },
            modifier = Modifier.fillMaxWidth()
        )
        if (biometricEnabled && !sessionEmail.isNullOrBlank()) {
            SecondaryButton(
                text = "Log in with biometrics",
                onClick = {
                    val activity = context as? FragmentActivity
                    if (activity == null) {
                        localError = "Biometric login is unavailable here."
                    } else {
                        BiometricHelper.authenticate(
                            activity, "Guardian login", "Confirm it is you",
                            onSuccess = onLoggedIn,
                            onError = { localError = it }
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        TextButton(onClick = onForgot, modifier = Modifier.fillMaxWidth()) { Text("Forgot password?") }
        TextButton(onClick = onRegister, modifier = Modifier.fillMaxWidth()) {
            Text("New to Guardian? Create account")
        }
        Text(
            viewModel.firebaseStatus,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun RegisterScreen(viewModel: ParentViewModel, onRegistered: () -> Unit, onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val authMessage by viewModel.authMessage.collectAsStateWithLifecycle()

    ScreenScaffold(title = "Create account", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AuthHeader("Create your parent account")
            if (localError != null) ErrorState(localError!!)
            if (authMessage != null) {
                SectionCard { Text(authMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it }, label = { Text("Your name") },
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            OutlinedTextField(
                value = email, onValueChange = { email = it }, label = { Text("Email") },
                leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            OutlinedTextField(
                value = password, onValueChange = { password = it }, label = { Text("Password (8+ characters)") },
                leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            OutlinedTextField(
                value = confirm, onValueChange = { confirm = it }, label = { Text("Confirm password") },
                leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            PremiumButton(
                text = "Create account",
                onClick = {
                    if (password != confirm) {
                        localError = "Passwords do not match."
                    } else {
                        localError = null
                        viewModel.register(name, email, password, onRegistered)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Passwords are stored only as a salted PBKDF2 hash on this device" +
                    if (viewModel.firebaseConfigured) " and in Firebase Authentication." else ".",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
fun ForgotPasswordScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    val authMessage by viewModel.authMessage.collectAsStateWithLifecycle()

    ScreenScaffold(title = "Forgot password", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AuthHeader("Reset your password")
            if (authMessage != null) {
                SectionCard { Text(authMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            OutlinedTextField(
                value = email, onValueChange = { email = it }, label = { Text("Account email") },
                leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            PremiumButton(
                text = "Email me a reset link",
                onClick = { viewModel.forgotPassword(email) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text("Local account reset", fontWeight = FontWeight.SemiBold)
            Text(
                "If Firebase is not configured, set a new password for the account stored on this device.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = newPassword, onValueChange = { newPassword = it },
                label = { Text("New password (8+ characters)") },
                leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            SecondaryButton(
                text = "Reset local password",
                onClick = { viewModel.resetLocalPassword(email, newPassword, onBack) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
