package com.guardian.parental.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.ErrorState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.parental.viewmodel.ParentViewModel

/**
 * Auth screens matched to the uploaded design artboards:
 * Login.dc_24, CreateAccount.dc_15, Forgot.dc_18 (390x844, Inter —
 * platform sans at design sizes; no Inter file is bundled).
 * The real Safenest logo drawable sits in the design's teal tile in
 * place of the artboard's SVG shield. There is NO "Continue with
 * Google" button or divider: no Google auth logic exists, so a fake
 * button is omitted rather than shown dead.
 */

/** Design logo tile: teal rounded square holding the real logo. */
@Composable
private fun LogoTile(sizeDp: Int, cornerDp: Int, logoDp: Int) {
    Box(
        Modifier.size(sizeDp.dp)
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(cornerDp.dp)),
        contentAlignment = Alignment.Center
    ) {
        GuardianLogo(sizeDp = logoDp)
    }
}

/** Centred header (Login.dc_24): 84dp tile, SAFENEST, 28sp title. */
@Composable
private fun AuthHeader(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LogoTile(sizeDp = 84, cornerDp = 26, logoDp = 68)
        Spacer(Modifier.height(10.dp))
        Text(
            "SAFENEST",
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.8.sp
        )
        Spacer(Modifier.height(28.dp))
        Text(
            title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center
        )
    }
}

/** Left-aligned 28sp title + 15sp subtitle (CreateAccount / Forgot). */
@Composable
private fun AuthTitle(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
    }
}

/** 44dp circular white back button with 1dp border (design chrome). */
@Composable
private fun AuthBackButton(onBack: () -> Unit) {
    IconButton(
        onClick = onBack,
        modifier = Modifier.size(44.dp)
            .background(MaterialTheme.colorScheme.surface, CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Design field: 13sp semibold label above a 56dp white input,
 * radius 16, 1dp #C9D8D4 border, 2dp teal border when focused
 * (Material3 OutlinedTextField focused thickness), 16sp text.
 */
@Composable
private fun AuthTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    icon: ImageVector,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, fontSize = 16.sp) },
            leadingIcon = {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            },
            trailingIcon = trailing,
            visualTransformation = visualTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = RoundedCornerShape(16.dp),
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.fillMaxWidth().height(56.dp),
            singleLine = true
        )
    }
}

@Composable
private fun PasswordVisibilityToggle(show: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = Modifier.size(44.dp)) {
        Icon(
            if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = if (show) "Hide password" else "Show password",
            modifier = Modifier.size(22.dp)
        )
    }
}

/** Forgot.dc_18 success banner: #DDF3E6 / #166534, radius 20. */
@Composable
private fun SuccessBanner(message: String) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bg = if (dark) GuardianColors.DarkSuccessBg else GuardianColors.SuccessBg
    val fg = if (dark) GuardianColors.DarkSuccessInk else GuardianColors.SuccessInk
    Row(
        Modifier.fillMaxWidth()
            .background(bg, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(message, color = fg, fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable
fun LoginScreen(
    viewModel: ParentViewModel,
    onLoggedIn: () -> Unit,
    onRegister: () -> Unit,
    onForgot: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    val authMessage by viewModel.authMessage.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 28.dp)
    ) {
        Spacer(Modifier.height(40.dp))
        AuthHeader("Welcome back", "Log in to see how your family is doing")
        if (authMessage != null) {
            Spacer(Modifier.height(16.dp))
            ErrorState(authMessage!!)
        }
        Spacer(Modifier.height(28.dp))
        AuthTextField(
            label = "Email",
            value = email,
            onValueChange = { email = it },
            placeholder = "name@example.com",
            icon = Icons.Rounded.Email,
            keyboardType = KeyboardType.Email
        )
        Spacer(Modifier.height(16.dp))
        AuthTextField(
            label = "Password",
            value = password,
            onValueChange = { password = it },
            placeholder = "Password",
            icon = Icons.Rounded.Lock,
            keyboardType = KeyboardType.Password,
            visualTransformation = if (showPassword) VisualTransformation.None
            else PasswordVisualTransformation(),
            trailing = { PasswordVisibilityToggle(showPassword) { showPassword = !showPassword } }
        )
        Row(
            Modifier.fillMaxWidth().height(44.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Forgot password?",
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clickable(role = Role.Button) { onForgot() }
                    .padding(horizontal = 4.dp, vertical = 12.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        PremiumButton(
            text = "Log in",
            onClick = { viewModel.login(email, password, onLoggedIn) },
            modifier = Modifier.fillMaxWidth()
        )
        // No "or" divider / Google button: no Google auth exists.
        Spacer(Modifier.weight(1f))
        SecondaryButton(
            text = "New to Safenest? Create account",
            onClick = onRegister,
            modifier = Modifier.fillMaxWidth(),
            bold = true
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "By continuing you agree to the Terms and Privacy policy.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Blocking email-verification screen (parent mode). Real Firebase link
 * by email — no OTP. Shown over everything until verified or signed out.
 * No design artboard; uses the Login.dc_24 header/chrome.
 */
@Composable
fun EmailVerificationScreen(
    viewModel: ParentViewModel,
    email: String,
    onVerified: () -> Unit,
    onSignOut: () -> Unit
) {
    val message by viewModel.emailVerificationMessage.collectAsStateWithLifecycle()
    val emailVerified by viewModel.emailVerified.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 28.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Spacer(Modifier.height(40.dp))
        AuthHeader(
            "Verify your email",
            "We sent a verification link to your inbox. Tap it, then come back here."
        )
        Spacer(Modifier.height(28.dp))
        Text(
            email,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        if (emailVerified == true) {
            SuccessBanner("Email verified")
        } else {
            SuccessBanner(message ?: "Verification link sent")
        }
        Spacer(Modifier.height(20.dp))
        PremiumButton(
            text = "I verified",
            onClick = { viewModel.checkEmailVerified(onVerified) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        SecondaryButton(
            text = "Refresh verification status",
            onClick = { viewModel.refreshEmailVerification() },
            modifier = Modifier.fillMaxWidth()
        )
        if (emailVerified != true) {
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = "Resend verification email",
                onClick = { viewModel.resendVerificationEmail() },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "Sign out",
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
                .clickable(role = Role.Button) { viewModel.logout(onSignOut) }
                .padding(vertical = 12.dp)
        )
    }
}

/** 0–4 strength score for the CreateAccount.dc_15 meter. */
private fun passwordStrength(password: String): Int {
    if (password.isEmpty()) return 0
    var score = 0
    if (password.length >= 8) score++
    if (password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++
    if (password.length >= 12 ||
        (password.any { it.isLowerCase() } && password.any { it.isUpperCase() })
    ) score++
    return score
}

@Composable
fun RegisterScreen(viewModel: ParentViewModel, onRegistered: () -> Unit, onBack: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    // Design shows the box ticked; it starts unticked here so consent
    // is a real choice, and account creation requires it.
    var agreed by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val authMessage by viewModel.authMessage.collectAsStateWithLifecycle()
    val strength = passwordStrength(password)
    val strengthLabel = when (strength) {
        1 -> "Weak"
        2 -> "Fair"
        3 -> "Good"
        4 -> "Strong"
        else -> ""
    }

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AuthBackButton(onBack)
            LogoTile(sizeDp = 44, cornerDp = 14, logoDp = 36)
        }
        Spacer(Modifier.height(20.dp))
        AuthTitle(
            "Create your account",
            "It takes a minute. Then pair your child's phone."
        )
        if (localError != null) {
            Spacer(Modifier.height(16.dp))
            ErrorState(localError!!)
        }
        if (authMessage != null) {
            Spacer(Modifier.height(16.dp))
            ErrorState(authMessage!!)
        }
        Spacer(Modifier.height(24.dp))
        AuthTextField(
            label = "Your name",
            value = name,
            onValueChange = { name = it },
            placeholder = "Full name",
            icon = Icons.Rounded.Person
        )
        Spacer(Modifier.height(14.dp))
        AuthTextField(
            label = "Email",
            value = email,
            onValueChange = { email = it },
            placeholder = "name@example.com",
            icon = Icons.Rounded.Email,
            keyboardType = KeyboardType.Email
        )
        Spacer(Modifier.height(14.dp))
        AuthTextField(
            label = "Password",
            value = password,
            onValueChange = { password = it },
            placeholder = "Password",
            icon = Icons.Rounded.Lock,
            keyboardType = KeyboardType.Password,
            visualTransformation = if (showPassword) VisualTransformation.None
            else PasswordVisualTransformation(),
            trailing = { PasswordVisibilityToggle(showPassword) { showPassword = !showPassword } }
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(4) { index ->
                Box(
                    Modifier.weight(1f).height(6.dp)
                        .background(
                            if (index < strength) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(3.dp)
                        )
                )
            }
            if (strengthLabel.isNotEmpty()) {
                Text(
                    strengthLabel,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Use 8 or more characters with a number and a symbol.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(14.dp))
        // Real confirm-password logic kept; the artboard has no
        // confirm field, so this is an extra design-styled field.
        AuthTextField(
            label = "Confirm password",
            value = confirm,
            onValueChange = { confirm = it },
            placeholder = "Repeat your password",
            icon = Icons.Rounded.Lock,
            keyboardType = KeyboardType.Password,
            visualTransformation = if (showPassword) VisualTransformation.None
            else PasswordVisualTransformation()
        )
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Checkbox) { agreed = !agreed },
            verticalAlignment = Alignment.Top
        ) {
            Box(
                Modifier.size(24.dp)
                    .background(
                        if (agreed) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surface,
                        RoundedCornerShape(8.dp)
                    )
                    .then(
                        if (agreed) Modifier
                        else Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(8.dp)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (agreed) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            val deep = MaterialTheme.colorScheme.onPrimaryContainer
            Text(
                buildAnnotatedString {
                    append("I agree to the ")
                    withStyle(SpanStyle(color = deep, fontWeight = FontWeight.SemiBold)) {
                        append("Terms")
                    }
                    append(" and ")
                    withStyle(SpanStyle(color = deep, fontWeight = FontWeight.SemiBold)) {
                        append("Privacy policy")
                    }
                    append(", and I will explain to my child what this app does.")
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
        Spacer(Modifier.height(20.dp))
        PremiumButton(
            text = "Create account",
            onClick = {
                when {
                    password != confirm -> localError = "Passwords do not match."
                    !agreed -> localError =
                        "Please agree to the Terms and Privacy policy first."
                    else -> {
                        localError = null
                        viewModel.register(name, email, password, onRegistered)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(24.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Already have an account? ",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp
            )
            Text(
                "Log in",
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable(role = Role.Button) { onBack() }
                    .padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
fun ForgotPasswordScreen(viewModel: ParentViewModel, onBack: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    val authMessage by viewModel.authMessage.collectAsStateWithLifecycle()
    val resetSent = authMessage?.let {
        it.contains("sent", ignoreCase = true) ||
            it.contains("check your email", ignoreCase = true)
    } == true

    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp)
            .verticalScroll(rememberScrollState())
    ) {
        AuthBackButton(onBack)
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier.size(64.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.LockReset,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        AuthTitle(
            "Reset your password",
            "Enter the email you signed up with. We will send you a link to choose a new password."
        )
        Spacer(Modifier.height(16.dp))
        AuthTextField(
            label = "Email",
            value = email,
            onValueChange = { email = it },
            placeholder = "name@example.com",
            icon = Icons.Rounded.Email,
            keyboardType = KeyboardType.Email
        )
        Spacer(Modifier.height(16.dp))
        PremiumButton(
            text = "Send reset link",
            onClick = { viewModel.forgotPassword(email) },
            modifier = Modifier.fillMaxWidth()
        )
        if (authMessage != null) {
            Spacer(Modifier.height(16.dp))
            if (resetSent) {
                // Design banner copy, minus its unverified
                // "works for 30 minutes" expiry claim.
                SuccessBanner(
                    "Check your email. Look in spam if you don't see it."
                )
            } else {
                ErrorState(authMessage!!)
            }
        }
        Spacer(Modifier.height(24.dp))
        // Real local-account reset kept; not on the artboard.
        SectionCard {
            Text("Local account reset", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(14.dp))
            AuthTextField(
                label = "New password",
                value = newPassword,
                onValueChange = { newPassword = it },
                placeholder = "8+ characters",
                icon = Icons.Rounded.Lock,
                keyboardType = KeyboardType.Password,
                visualTransformation = PasswordVisualTransformation()
            )
            Spacer(Modifier.height(14.dp))
            SecondaryButton(
                text = "Reset local password",
                onClick = { viewModel.resetLocalPassword(email, newPassword, onBack) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(24.dp))
        SecondaryButton(
            text = "Back to log in",
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            cornerRadius = 16.dp
        )
    }
}
