package com.guardian.parental.child.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.guardian.core.call.CallPhase
import com.guardian.core.data.RemoteCommand
import com.guardian.core.designsystem.ConfirmationDialog
import com.guardian.core.designsystem.ConnectionIndicator
import com.guardian.core.designsystem.DeviceConnectionStatus
import com.guardian.core.designsystem.ErrorState
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.GuardianTopBar
import com.guardian.core.designsystem.LocationCard
import com.guardian.core.designsystem.PermissionStatusCard
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.SettingToggleRow
import com.guardian.core.designsystem.UsageStatisticsCard
import com.guardian.core.logic.Format
import com.guardian.core.security.BiometricHelper
import com.guardian.core.ui.ConnectionScreen
import com.guardian.core.ui.LegalScreen
import com.guardian.core.ui.MessagesScreen
import com.guardian.core.ui.PRIVACY_POLICY_TEXT
import com.guardian.core.ui.SplashScreen
import com.guardian.core.ui.TERMS_TEXT
import com.guardian.core.ui.VaultScreen
import com.guardian.parental.child.service.ScreenShareService
import com.guardian.parental.child.viewmodel.ChildViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

object ChildRoutes {
    const val SPLASH = "splash"
    const val SETUP = "setup"
    const val HOME = "home"
    const val MESSAGES = "messages"
    const val VAULT = "vault"
    const val SETTINGS = "settings"
    const val CONNECTION = "connection"
    const val CALL = "call"
    const val PRIVACY = "privacy"
    const val TERMS = "terms"
}

private val bottomRoutes = listOf(
    ChildRoutes.HOME, ChildRoutes.MESSAGES, ChildRoutes.VAULT, ChildRoutes.SETTINGS
)

private fun hasMicPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

private fun approvalIcon(type: String): ImageVector = when (type) {
    "PHOTO_REQUEST" -> Icons.Filled.CameraAlt
    "VIDEO_REQUEST" -> Icons.Filled.Videocam
    "CALL_REQUEST", "CALL", "DIAL_REQUEST" -> Icons.Filled.Call
    "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "FLASHLIGHT_TOGGLE" -> Icons.Filled.FlashlightOn
    "GALLERY_SYNC", "GALLERY_DOWNLOAD" -> Icons.Filled.PhotoLibrary
    else -> Icons.Filled.Shield
}

private fun approvalExplanation(command: RemoteCommand): String = when (command.type) {
    "SCREENSHOT_REQUEST" ->
        "Your parent wants one screenshot of this phone's screen. It only happens if you approve " +
            "and then accept Android's screen-capture prompt. You can also turn on auto-approve in Settings."
    "PHOTO_REQUEST" ->
        "Your parent wants a photo. The camera only opens if you approve, and you take the photo yourself."
    "VIDEO_REQUEST" ->
        "Your parent wants a video. The camera only opens if you approve, and you record it yourself."
    "SCREEN_SHARE_REQUEST", "SCREEN_SHARE" ->
        "Your parent wants to see this phone's screen live. It only starts if you approve and accept " +
            "Android's screen-capture prompt. A notification with Stop stays visible the whole time."
    "CALL_REQUEST", "CALL" ->
        "Your parent wants a voice call. The microphone only turns on if you approve."
    "DIAL_REQUEST" ->
        "Your parent wants you to call ${command.payload}. Tap Call and the dialer opens " +
            "with the number filled in — you press the call button yourself. " +
            "No call is placed automatically."
    "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "FLASHLIGHT_TOGGLE" ->
        "Your parent wants to change the flashlight. A notification stays visible while it is on. " +
            "You can allow this automatically in Settings > Remote features."
    "OPEN_APP" -> {
        val label = command.payload.split("|", limit = 2).getOrNull(1)
            ?.ifBlank { null } ?: command.payload.substringBefore("|")
        "Your parent wants to open \"$label\" on this phone."
    }
    "GALLERY_SYNC" ->
        "Your parent wants your gallery index (photo/video names and thumbnails). Originals stay on " +
            "this phone. This needs the media permission you grant in Guardian Child."
    "GALLERY_DOWNLOAD" -> {
        val name = command.payload.split("|").let { parts ->
            if (parts.size >= 5) parts.subList(2, parts.size - 2).joinToString("|") else "a gallery file"
        }
        "Your parent wants to download \"$name\" from your gallery."
    }
    else -> "Your parent sent a request. It only happens if you approve."
}

@Composable
fun ChildApp(viewModel: ChildViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val pairedParent by viewModel.pairedParentName.collectAsStateWithLifecycle()
    val pendingApproval by viewModel.pendingApproval.collectAsStateWithLifecycle()
    val autoAction by viewModel.autoAction.collectAsStateWithLifecycle()

    // Command currently going through a system launcher (consent/camera/mic).
    var activeCommand by remember { mutableStateOf<RemoteCommand?>(null) }
    var activeCaptureFile by remember { mutableStateOf<File?>(null) }
    var projectionMode by remember { mutableStateOf<String?>(null) } // screenshot | share

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val command = activeCommand
        val mode = projectionMode
        activeCommand = null
        projectionMode = null
        if (command != null) {
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                if (mode == "screenshot") {
                    // Service captures one frame, uploads, reports, then stops.
                    ScreenShareService.startScreenshot(
                        context, result.resultCode, result.data!!, command.remoteId
                    )
                } else {
                    ScreenShareService.start(context, result.resultCode, result.data!!)
                    viewModel.reportResult(
                        command, "Completed",
                        resultText = "Screen sharing started on child device (visible notification with Stop)."
                    )
                }
            } else {
                viewModel.reportResult(
                    command, "Failed",
                    resultText = "Declined/cancelled on child device."
                )
            }
        }
    }
    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val command = activeCommand
        val file = activeCaptureFile
        activeCommand = null
        activeCaptureFile = null
        if (command != null && file != null) {
            if (success) {
                viewModel.uploadCapture(command, file, "image/jpeg")
            } else {
                viewModel.reportResult(
                    command, "Failed",
                    resultText = "Declined/cancelled on child device."
                )
            }
        }
    }
    val captureVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CaptureVideo()
    ) { success ->
        val command = activeCommand
        val file = activeCaptureFile
        activeCommand = null
        activeCaptureFile = null
        if (command != null && file != null) {
            if (success) {
                viewModel.uploadCapture(command, file, "video/mp4")
            } else {
                viewModel.reportResult(
                    command, "Failed",
                    resultText = "Declined/cancelled on child device."
                )
            }
        }
    }
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val command = activeCommand
        activeCommand = null
        if (command != null) {
            if (granted) {
                viewModel.approveCallRequest(command)
            } else {
                viewModel.reportResult(
                    command, "Failed",
                    resultText = "Microphone permission denied on child device."
                )
                viewModel.setStatusMessage("Microphone permission denied, so the call was not answered.")
            }
        }
    }

    /** Launches the system UI for a capture/share/call command (dialog or auto). */
    fun startCommandFlow(command: RemoteCommand) {
        try {
            when (command.type) {
                "SCREENSHOT_REQUEST", "SCREEN_SHARE_REQUEST", "SCREEN_SHARE" -> {
                    activeCommand = command
                    projectionMode = if (command.type == "SCREENSHOT_REQUEST") "screenshot" else "share"
                    val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                        as MediaProjectionManager
                    mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
                }
                "PHOTO_REQUEST", "VIDEO_REQUEST" -> {
                    val isVideo = command.type == "VIDEO_REQUEST"
                    val dir = File(context.cacheDir, "captures").apply { mkdirs() }
                    val file = File(
                        dir,
                        if (isVideo) "video-${System.currentTimeMillis()}.mp4"
                        else "photo-${System.currentTimeMillis()}.jpg"
                    )
                    val uri = FileProvider.getUriForFile(
                        context, "${context.packageName}.fileprovider", file
                    )
                    activeCommand = command
                    activeCaptureFile = file
                    if (isVideo) captureVideoLauncher.launch(uri) else takePictureLauncher.launch(uri)
                }
                "DIAL_REQUEST" -> {
                    // Prefilled dialer only (ACTION_DIAL): child presses Call.
                    val number = command.payload.filter { it.isDigit() || it == '+' }
                    val dialIntent = Intent(
                        Intent.ACTION_DIAL,
                        android.net.Uri.parse("tel:" + android.net.Uri.encode(number))
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(dialIntent)
                    viewModel.reportResult(
                        command, "Completed",
                        resultText = "Dialer opened on child device for $number; " +
                            "the child presses Call themselves."
                    )
                }
                "CALL_REQUEST", "CALL" -> {
                    if (hasMicPermission(context)) {
                        viewModel.approveCallRequest(command)
                    } else {
                        activeCommand = command
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
                else -> viewModel.executeApprovedCommand(command)
            }
        } catch (e: Exception) {
            activeCommand = null
            activeCaptureFile = null
            projectionMode = null
            viewModel.reportResult(
                command, "Failed",
                resultText = "Could not open the system screen on child device: ${e.message ?: "unknown error"}. " +
                    "Open Guardian Child and ask your parent to try again."
            )
        }
    }

    // Standing-consent auto path: skip our dialog, launch system UI directly.
    LaunchedEffect(autoAction) {
        val command = autoAction ?: return@LaunchedEffect
        viewModel.consumeAutoAction()
        startCommandFlow(command)
    }

    Scaffold(
        bottomBar = {
            if (currentRoute in bottomRoutes) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.HOME,
                        onClick = { navController.navigateTopLevel(ChildRoutes.HOME) },
                        icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.MESSAGES,
                        onClick = { navController.navigateTopLevel(ChildRoutes.MESSAGES) },
                        icon = { Icon(Icons.Filled.Send, contentDescription = "Messages") },
                        label = { Text("Messages") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.VAULT,
                        onClick = { navController.navigateTopLevel(ChildRoutes.VAULT) },
                        icon = { Icon(Icons.Filled.Lock, contentDescription = "Vault") },
                        label = { Text("Vault") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.SETTINGS,
                        onClick = { navController.navigateTopLevel(ChildRoutes.SETTINGS) },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = ChildRoutes.SPLASH,
            modifier = Modifier.padding(padding)
        ) {
            composable(ChildRoutes.SPLASH) {
                SplashScreen("Stay safe, stay connected")
                LaunchedEffect(pairedParent) {
                    delay(1400)
                    val destination = if (pairedParent.isNullOrBlank()) ChildRoutes.SETUP else ChildRoutes.HOME
                    navController.navigate(destination) {
                        popUpTo(ChildRoutes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            composable(ChildRoutes.SETUP) {
                SetupScreen(
                    viewModel = viewModel,
                    onPaired = {
                        navController.navigate(ChildRoutes.HOME) {
                            popUpTo(ChildRoutes.SETUP) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(ChildRoutes.HOME) {
                ChildHomeScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
            }
            composable(ChildRoutes.MESSAGES) {
                val messages by viewModel.messages.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { viewModel.markMessagesRead() }
                Column {
                    GuardianTopBar(title = "Messages with parent")
                    MessagesScreen(
                        messages = messages,
                        myRole = "CHILD",
                        onSend = { viewModel.sendMessage(it) },
                        cloudConfigured = viewModel.firebaseConfigured,
                        onSendVoice = { file, durationSec -> viewModel.sendVoice(file, durationSec) }
                    )
                }
            }
            composable(ChildRoutes.VAULT) {
                Column {
                    GuardianTopBar(title = "My vault")
                    VaultScreen(repository = viewModel.repository)
                }
            }
            composable(ChildRoutes.SETTINGS) {
                ChildSettingsScreen(
                    viewModel = viewModel,
                    navigate = { navController.navigate(it) },
                    onDisconnected = {
                        navController.navigate(ChildRoutes.SETUP) {
                            popUpTo(ChildRoutes.HOME) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(ChildRoutes.CONNECTION) {
                val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
                val cloudSync by viewModel.cloudSyncEnabled.collectAsStateWithLifecycle()
                val lastSync by viewModel.lastSyncMillis.collectAsStateWithLifecycle()
                val pending by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
                Column {
                    GuardianTopBar(title = "Connection", onBack = { navController.popBackStack() })
                    ConnectionScreen(
                        isOnline = info?.isOnline == true,
                        networkType = info?.networkType ?: "Unknown",
                        cloudConfigured = viewModel.firebaseConfigured,
                        cloudSyncEnabled = cloudSync,
                        lastSyncMillis = lastSync,
                        pendingCount = pending,
                        onToggleCloudSync = { viewModel.setCloudSync(it) },
                        onSyncNow = { viewModel.syncNow() }
                    )
                }
            }
            composable(ChildRoutes.CALL) {
                IncomingCallScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(ChildRoutes.PRIVACY) {
                Column {
                    GuardianTopBar(title = "Privacy policy", onBack = { navController.popBackStack() })
                    LegalScreen("Privacy policy", PRIVACY_POLICY_TEXT)
                }
            }
            composable(ChildRoutes.TERMS) {
                Column {
                    GuardianTopBar(title = "Terms of service", onBack = { navController.popBackStack() })
                    LegalScreen("Terms of service", TERMS_TEXT)
                }
            }
        }
    }

    // Approval dialog at the root: visible on any screen, never auto-executed.
    val pending = pendingApproval
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { viewModel.denyPendingApproval() },
            icon = { Icon(approvalIcon(pending.type), contentDescription = null) },
            title = { Text(ChildViewModel.approvalTitle(pending.type)) },
            text = { Text(approvalExplanation(pending)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearPendingApproval()
                    startCommandFlow(pending)
                }) { Text(if (pending.type == "DIAL_REQUEST") "Call" else "Approve") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.denyPendingApproval() }) {
                    Text(if (pending.type == "DIAL_REQUEST") "Decline" else "Deny")
                }
            }
        )
    }
}

private fun androidx.navigation.NavController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun SetupScreen(viewModel: ChildViewModel, onPaired: () -> Unit) {
    val context = LocalContext.current
    val signedInEmail by viewModel.signedInEmail.collectAsStateWithLifecycle()
    var code by remember { mutableStateOf("") }
    var parentName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        GuardianLogo(sizeDp = 88)
        Text("GUARDIAN", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Connect with your parent. Nothing is shared secretly — you can always see what is on, and turn it off.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (message != null) {
            if (isError) ErrorState(message!!) else SectionCard { Text(message!!) }
        }
        OutlinedTextField(
            value = parentName, onValueChange = { parentName = it },
            label = { Text("Parent's name") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        if (signedInEmail != null) {
            SectionCard {
                Text("Signed in as $signedInEmail", fontWeight = FontWeight.SemiBold)
                Text(
                    "This phone is already signed in with the parent account, so live sync can start after pairing.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else if (viewModel.firebaseConfigured) {
            Text(
                "Sign in with the same parent account used in the Parent app:",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = email, onValueChange = { email = it },
                label = { Text("Parent's email") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            OutlinedTextField(
                value = password, onValueChange = { password = it },
                label = { Text("Parent's password") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
        }
        OutlinedTextField(
            value = code,
            onValueChange = { code = it.filter { c -> c.isDigit() }.take(6) },
            label = { Text("6-digit code from parent's phone") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        SecondaryButton(
            text = "Scan parent's QR code",
            onClick = {
                val activity = context as? FragmentActivity
                if (activity == null) {
                    message = "QR scanning is unavailable here."
                    isError = true
                } else {
                    GmsBarcodeScanning.getClient(activity).startScan()
                        .addOnSuccessListener { barcode ->
                            code = viewModel.pairingManager.normalize(barcode.rawValue ?: "")
                            message = "QR scanned. Check the code, then approve pairing."
                            isError = false
                        }
                        .addOnFailureListener { error ->
                            message = "Scan failed: ${error.message}"
                            isError = true
                        }
                        .addOnCanceledListener {
                            message = "Scan cancelled."
                            isError = false
                        }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        PremiumButton(
            text = if (busy) "Pairing…" else "Approve pairing",
            onClick = {
                busy = true
                viewModel.approvePairing(code, parentName, email, password) { success, text ->
                    busy = false
                    message = text
                    isError = !success
                    if (success) onPaired()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            icon = Icons.Filled.Check
        )
        Text(
            viewModel.firebaseStatus,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun SignInCard(viewModel: ChildViewModel) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    SectionCard {
        Text("Sign in to start live sync", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "This device is paired but not signed in. Sign in with the same parent account " +
                "used in the Parent app so messages, calls and requests can reach this phone.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Parent's email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Parent's password") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        if (message != null) {
            Spacer(Modifier.height(8.dp))
            Text(message!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        PremiumButton(
            text = if (busy) "Signing in…" else "Sign in",
            onClick = {
                busy = true
                viewModel.signInParent(email, password) { _, text ->
                    busy = false
                    message = text
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy
        )
    }
}

private fun formatCallDuration(startedAtMillis: Long, nowMillis: Long): String {
    if (startedAtMillis <= 0L) return "0:00"
    val seconds = ((nowMillis - startedAtMillis) / 1000).coerceAtLeast(0)
    return "${seconds / 60}:${String.format("%02d", seconds % 60)}"
}

@Composable
fun ChildHomeScreen(viewModel: ChildViewModel, navigate: (String) -> Unit) {
    val context = LocalContext.current
    val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
    val parentName by viewModel.pairedParentName.collectAsStateWithLifecycle()
    val signedInEmail by viewModel.signedInEmail.collectAsStateWithLifecycle()
    val locationSharing by viewModel.locationSharingEnabled.collectAsStateWithLifecycle()
    val latestLocation by viewModel.latestLocation.collectAsStateWithLifecycle()
    val todayMinutes by viewModel.todayUsageMinutes.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val bedtime by viewModel.bedtime.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isSharingScreen by ScreenShareService.isSharing.collectAsStateWithLifecycle()
    val frames by ScreenShareService.framesCaptured.collectAsStateWithLifecycle()
    val flashlightOn by viewModel.flashlightOn.collectAsStateWithLifecycle()
    val galleryStatus by viewModel.galleryStatus.collectAsStateWithLifecycle()
    val galleryItems by viewModel.galleryItems.collectAsStateWithLifecycle()
    val incomingCall by viewModel.incomingCall.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val remotePaused by viewModel.remotePaused.collectAsStateWithLifecycle()
    val gallerySharing by viewModel.gallerySharing.collectAsStateWithLifecycle()

    var locationPermission by remember { mutableStateOf(viewModel.hasLocationPermission) }
    var mediaPermission by remember { mutableStateOf(viewModel.hasMediaPermission) }
    var notificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    var showSosConfirm by remember { mutableStateOf(false) }
    var micAction by remember { mutableStateOf<String?>(null) } // accept | start
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        locationPermission = result.values.any { it }
        if (locationPermission) viewModel.shareLocationNow()
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationPermission = granted }
    val mediaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        mediaPermission = result.values.any { it } || viewModel.hasMediaPermission
        viewModel.setStatusMessage(
            if (mediaPermission) {
                "Media permission granted. Tap \"Share gallery index\" when you are ready."
            } else {
                "Media permission not granted, so your gallery stays private."
            }
        )
    }
    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenShareService.start(context, result.resultCode, result.data!!)
        }
    }
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = micAction
        micAction = null
        if (!granted) {
            viewModel.setStatusMessage("Microphone permission denied, so the call cannot start.")
        } else if (action == "accept") {
            viewModel.acceptCallUi()
            navigate(ChildRoutes.CALL)
        } else if (action == "start") {
            viewModel.startCallToParent()
            navigate(ChildRoutes.CALL)
        }
    }

    fun acceptCallWithMic() {
        if (hasMicPermission(context)) {
            viewModel.acceptCallUi()
            navigate(ChildRoutes.CALL)
        } else {
            micAction = "accept"
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun startCallWithMic() {
        if (hasMicPermission(context)) {
            viewModel.startCallToParent()
            navigate(ChildRoutes.CALL)
        } else {
            micAction = "start"
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refresh()
        mediaPermission = viewModel.hasMediaPermission
    }
    LaunchedEffect(callState.phase) {
        while (callState.phase == CallPhase.CONNECTED || callState.phase == CallPhase.CONNECTING) {
            nowMillis = System.currentTimeMillis()
            delay(1000)
        }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GuardianLogo(sizeDp = 44)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Hi! You're protected", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Connected parent: ${parentName ?: "not paired"}" +
                        (signedInEmail?.let { " • $it" } ?: ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ConnectionIndicator(
                when {
                    info?.isOnline != true -> DeviceConnectionStatus.OFFLINE
                    else -> DeviceConnectionStatus.ONLINE
                }
            )
        }

        if (locationSharing || isSharingScreen || remotePaused || gallerySharing) {
            Row(
                Modifier.fillMaxWidth()
                    .background(GuardianColors.Warning.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = GuardianColors.Warning)
                Spacer(Modifier.width(8.dp))
                Text(
                    buildString {
                        if (remotePaused) append("Remote features are PAUSED. ")
                        if (locationSharing) append("Location sharing is ON. ")
                        if (gallerySharing) append("Gallery sharing is ON. ")
                        if (isSharingScreen) append("Screen sharing is ON ($frames frames). ")
                        append("You can change these in Settings at any time.")
                    },
                    color = GuardianColors.Warning,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (signedInEmail == null && viewModel.firebaseConfigured) {
            SignInCard(viewModel)
        }

        if (incomingCall != null && callState.phase == CallPhase.IDLE) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Call, contentDescription = null, tint = GuardianColors.Accent)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Parent is calling…", fontWeight = FontWeight.Bold)
                        Text(
                            "Microphone only turns on if you accept.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PremiumButton(
                        text = "Accept",
                        onClick = { acceptCallWithMic() },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Call
                    )
                    SecondaryButton(
                        text = "Reject",
                        onClick = { viewModel.rejectCallUi() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (callState.phase == CallPhase.RINGING_OUT ||
            callState.phase == CallPhase.CONNECTING ||
            callState.phase == CallPhase.CONNECTED
        ) {
            SectionCard {
                Text(
                    when (callState.phase) {
                        CallPhase.RINGING_OUT -> "Calling parent…"
                        CallPhase.CONNECTING -> "Connecting call…"
                        else -> "In call with parent • " +
                            formatCallDuration(callState.startedAtMillis, nowMillis)
                    },
                    fontWeight = FontWeight.Bold
                )
                if (callState.message.isNotBlank()) {
                    Text(callState.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(
                        text = if (callState.muted) "Unmute" else "Mute",
                        onClick = { viewModel.setCallMuted(!callState.muted) },
                        modifier = Modifier.weight(1f)
                    )
                    PremiumButton(
                        text = "End call",
                        onClick = { viewModel.endCall() },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.CallEnd
                    )
                }
            }
        }

        if (statusMessage != null) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(statusMessage!!, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { viewModel.clearStatusMessage() }) { Text("Dismiss") }
                }
            }
        }

        PremiumButton(
            text = "🆘 SOS — I need help",
            onClick = { showSosConfirm = true },
            modifier = Modifier.fillMaxWidth()
        )

        UsageStatisticsCard(
            title = "Screen time today (limit ${Format.durationMinutes(dailyLimit.toLong())}, bedtime $bedtime)",
            usedMinutes = todayMinutes,
            limitMinutes = dailyLimit.toLong()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(
                text = "Ask for 30 more min",
                onClick = { viewModel.requestMoreTime(30) },
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Message parent",
                onClick = { navigate(ChildRoutes.MESSAGES) },
                modifier = Modifier.weight(1f)
            )
        }

        SectionCard {
            SettingToggleRow(
                title = "Share my location",
                subtitle = "Only while this is ON and Android location permission is granted",
                checked = locationSharing,
                onCheckedChange = { viewModel.setLocationSharing(it) }
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Share location now",
                onClick = {
                    if (!locationPermission) {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    } else {
                        viewModel.shareLocationNow()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        LocationCard(
            sharingEnabled = locationSharing,
            latitude = latestLocation?.latitude,
            longitude = latestLocation?.longitude,
            updatedAtMillis = latestLocation?.recordedAtMillis ?: 0L
        )

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (flashlightOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                    contentDescription = null,
                    tint = GuardianColors.Accent
                )
                Spacer(Modifier.width(12.dp))
                Text("Flashlight", fontWeight = FontWeight.SemiBold)
            }
            SettingToggleRow(
                title = if (flashlightOn) "Flashlight is ON" else "Flashlight is OFF",
                subtitle = "Turn it off here anytime, even if your parent turned it on",
                checked = flashlightOn,
                onCheckedChange = { viewModel.setFlashlightLocal(it) }
            )
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = GuardianColors.Accent)
                Spacer(Modifier.width(12.dp))
                Text("Gallery", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    !mediaPermission ->
                        "Media permission is not granted, so your gallery stays private. " +
                            "Grant it only if you want to share your gallery index with your parent."
                    gallerySharing ->
                        "Media permission granted and Gallery sharing is ON in Settings, so your parent " +
                            "can sync the index and request files. Originals upload only for requested items."
                    else ->
                        "Media permission granted. Gallery sharing is OFF in Settings, so parent requests " +
                            "ask you first. You can share the index yourself below."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (galleryItems.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "${galleryItems.size} photo(s)/video(s) in the shared index.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (galleryStatus != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    galleryStatus!!,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(12.dp))
            if (!mediaPermission) {
                SecondaryButton(
                    text = "Grant photo/video permission",
                    onClick = {
                        mediaLauncher.launch(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                arrayOf(
                                    Manifest.permission.READ_MEDIA_IMAGES,
                                    Manifest.permission.READ_MEDIA_VIDEO
                                )
                            } else {
                                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
            }
            SecondaryButton(
                text = "Share gallery index",
                onClick = {
                    if (!mediaPermission) {
                        mediaLauncher.launch(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                arrayOf(
                                    Manifest.permission.READ_MEDIA_IMAGES,
                                    Manifest.permission.READ_MEDIA_VIDEO
                                )
                            } else {
                                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                            }
                        )
                    } else {
                        viewModel.syncGallery()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionCard {
            Text("Screen sharing", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                if (isSharingScreen) {
                    "Sharing is ON. A notification with a Stop button is always visible."
                } else {
                    "Off. Sharing only starts when you tap below (or approve a parent request) " +
                        "and accept Android's permission dialog."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            if (isSharingScreen) {
                PremiumButton(
                    text = "Stop sharing my screen",
                    onClick = { ScreenShareService.stop(context) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                SecondaryButton(
                    text = "Start screen sharing",
                    onClick = {
                        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                            as MediaProjectionManager
                        mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        PremiumButton(
            text = "Call parent",
            onClick = { startCallWithMic() },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Filled.Call
        )
        SecondaryButton(
            text = "Open call screen",
            onClick = { navigate(ChildRoutes.CALL) },
            modifier = Modifier.fillMaxWidth()
        )

        Text("Safety rules", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        if (rules.isEmpty()) {
            Text("No safety rules yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            rules.forEach { rule ->
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Shield,
                            contentDescription = null,
                            tint = if (rule.enabled) GuardianColors.Success else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rule.title, fontWeight = FontWeight.SemiBold)
                            Text(rule.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "Value: ${rule.value} • ${if (rule.enabled) "On" else "Off"}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        Text("Permissions", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        PermissionStatusCard(
            title = "Location",
            description = "Lets you share location when you turn sharing on.",
            granted = locationPermission,
            onRequest = {
                locationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        )
        PermissionStatusCard(
            title = "Photos & videos",
            description = "Lets you share your gallery index when you choose to.",
            granted = mediaPermission,
            onRequest = {
                mediaLauncher.launch(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        arrayOf(
                            Manifest.permission.READ_MEDIA_IMAGES,
                            Manifest.permission.READ_MEDIA_VIDEO
                        )
                    } else {
                        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                )
            }
        )
        PermissionStatusCard(
            title = "Notifications",
            description = "Safety reminders and Guardian alerts.",
            granted = notificationPermission,
            onRequest = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    notificationPermission = true
                }
            }
        )
        PermissionStatusCard(
            title = "Usage access",
            description = "Shows your real screen time. Granted in Android Settings.",
            granted = viewModel.hasUsageAccess,
            onRequest = {
                try {
                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                } catch (e: Exception) {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
        )
        Text(
            "Battery ${info?.batteryPercent ?: 0}% • ${info?.networkType ?: "Unknown network"} • " +
                viewModel.firebaseStatus,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }

    if (showSosConfirm) {
        ConfirmationDialog(
            title = "Send SOS?",
            message = "An SOS alert will be sent to ${parentName ?: "your parent"}. If this is an emergency, also call your parent or your local emergency number.",
            confirmText = "Send SOS",
            onConfirm = {
                showSosConfirm = false
                viewModel.sendSos()
            },
            onDismiss = { showSosConfirm = false }
        )
    }
}

@Composable
fun IncomingCallScreen(viewModel: ChildViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val incomingCall by viewModel.incomingCall.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    var micAction by remember { mutableStateOf<String?>(null) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = micAction
        micAction = null
        if (!granted) {
            viewModel.setStatusMessage("Microphone permission denied, so the call cannot start.")
        } else if (action == "accept") {
            viewModel.acceptCallUi()
        } else if (action == "start") {
            viewModel.startCallToParent()
        }
    }

    fun acceptWithMic() {
        if (hasMicPermission(context)) viewModel.acceptCallUi()
        else {
            micAction = "accept"
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun startWithMic() {
        if (hasMicPermission(context)) viewModel.startCallToParent()
        else {
            micAction = "start"
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(callState.phase) {
        while (callState.phase == CallPhase.CONNECTED) {
            nowMillis = System.currentTimeMillis()
            delay(1000)
        }
    }

    val ringing = incomingCall != null && callState.phase == CallPhase.IDLE
    Column {
        GuardianTopBar(title = "Guardian call", onBack = onBack)
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(32.dp))
            GuardianLogo(sizeDp = 96)
            Text(
                when {
                    ringing -> "Parent is calling…"
                    callState.phase == CallPhase.RINGING_OUT -> "Calling parent…"
                    callState.phase == CallPhase.CONNECTING -> "Connecting…"
                    callState.phase == CallPhase.CONNECTED ->
                        "Connected • ${formatCallDuration(callState.startedAtMillis, nowMillis)}"
                    callState.phase == CallPhase.ENDED -> "Call ended"
                    callState.phase == CallPhase.FAILED -> "Call failed"
                    else -> "No incoming call"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                callState.message.ifBlank {
                    "Microphone only turns on if you accept or start a call. Nothing is recorded secretly."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (statusMessage != null) {
                Text(statusMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                ringing || callState.phase == CallPhase.RINGING_IN -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PremiumButton(
                            text = "Accept",
                            onClick = { acceptWithMic() },
                            modifier = Modifier.weight(1f),
                            icon = Icons.Filled.Call
                        )
                        SecondaryButton(
                            text = "Reject",
                            onClick = { viewModel.rejectCallUi() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                callState.phase == CallPhase.RINGING_OUT ||
                    callState.phase == CallPhase.CONNECTING ||
                    callState.phase == CallPhase.CONNECTED -> {
                    if (callState.phase == CallPhase.CONNECTED) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (callState.muted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = null,
                                tint = GuardianColors.Accent
                            )
                            Text(if (callState.muted) "You are muted" else "Microphone is on")
                        }
                        SecondaryButton(
                            text = if (callState.muted) "Unmute" else "Mute",
                            onClick = { viewModel.setCallMuted(!callState.muted) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    PremiumButton(
                        text = "End call",
                        onClick = { viewModel.endCall() },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.CallEnd
                    )
                }
                callState.phase == CallPhase.ENDED || callState.phase == CallPhase.FAILED -> {
                    PremiumButton(
                        text = "Call parent",
                        onClick = {
                            viewModel.resetCall()
                            startWithMic()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.Call
                    )
                    SecondaryButton(
                        text = "Back",
                        onClick = {
                            viewModel.resetCall()
                            onBack()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> {
                    PremiumButton(
                        text = "Call parent",
                        onClick = { startWithMic() },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.Call
                    )
                    SecondaryButton(
                        text = "Back",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun ChildSettingsScreen(
    viewModel: ChildViewModel,
    navigate: (String) -> Unit,
    onDisconnected: () -> Unit
) {
    val context = LocalContext.current
    val parentName by viewModel.pairedParentName.collectAsStateWithLifecycle()
    val signedInEmail by viewModel.signedInEmail.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val biometric by viewModel.biometricEnabled.collectAsStateWithLifecycle()
    val notifications by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val locationSharing by viewModel.locationSharingEnabled.collectAsStateWithLifecycle()
    val isSharingScreen by ScreenShareService.isSharing.collectAsStateWithLifecycle()
    val remotePaused by viewModel.remotePaused.collectAsStateWithLifecycle()
    val autoScreenshot by viewModel.autoScreenshot.collectAsStateWithLifecycle()
    val autoPhotoVideo by viewModel.autoPhotoVideo.collectAsStateWithLifecycle()
    val gallerySharing by viewModel.gallerySharing.collectAsStateWithLifecycle()
    val flashlightControl by viewModel.flashlightControl.collectAsStateWithLifecycle()
    val openAppControl by viewModel.openAppControl.collectAsStateWithLifecycle()
    val screenShareAuto by viewModel.screenShareAuto.collectAsStateWithLifecycle()
    val callAutoAnswer by viewModel.callAutoAnswer.collectAsStateWithLifecycle()
    val backgroundConnection by viewModel.backgroundConnection.collectAsStateWithLifecycle()
    var showDisconnect by remember { mutableStateOf(false) }
    var showSwitchMode by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var localMessage by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (localMessage != null) {
            SectionCard { Text(localMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        SectionCard {
            Text("Connected parent", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(parentName ?: "Not paired", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                signedInEmail?.let { "Signed in as $it" }
                    ?: "Not signed in — sign in on Home so live sync can start.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = "Disconnect parent",
                onClick = { showDisconnect = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
        SectionCard {
            Text("Remote features", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Choose what your parent can do without asking each time. Anything left OFF " +
                    "asks you first with an Approve/Deny dialog. Everything is always visible — " +
                    "a notification is shown for every remote action.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SettingToggleRow(
                title = "Pause all remote features",
                subtitle = "While ON, parent remote requests are blocked on this phone",
                checked = remotePaused,
                onCheckedChange = { viewModel.setRemotePaused(it) }
            )
            SettingToggleRow(
                title = "Auto-approve screenshots",
                subtitle = "Parent screenshot requests skip the Guardian dialog (Android still asks)",
                checked = autoScreenshot,
                onCheckedChange = { viewModel.setAutoScreenshot(it) }
            )
            SettingToggleRow(
                title = "Auto-approve photo/video requests",
                subtitle = "The system camera opens directly; you still take the photo/video",
                checked = autoPhotoVideo,
                onCheckedChange = { viewModel.setAutoPhotoVideo(it) }
            )
            SettingToggleRow(
                title = "Gallery sharing",
                subtitle = "Parent can sync your gallery index and download requested files " +
                    "(needs media permission granted on Home)",
                checked = gallerySharing,
                onCheckedChange = { viewModel.setGallerySharing(it) }
            )
            SettingToggleRow(
                title = "Flashlight control",
                subtitle = "Parent can turn the flashlight on/off without asking (notification shown)",
                checked = flashlightControl,
                onCheckedChange = { viewModel.setFlashlightControl(it) }
            )
            SettingToggleRow(
                title = "Open-app control",
                subtitle = "Parent can open apps on this phone without asking (notification shown)",
                checked = openAppControl,
                onCheckedChange = { viewModel.setOpenAppControl(it) }
            )
            SettingToggleRow(
                title = "Screen-share auto-accept",
                subtitle = "Parent screen-share requests skip the Guardian dialog (Android still asks)",
                checked = screenShareAuto,
                onCheckedChange = { viewModel.setScreenShareAuto(it) }
            )
            SettingToggleRow(
                title = "Call auto-answer",
                subtitle = "Parent calls answer automatically if microphone permission is already granted",
                checked = callAutoAnswer,
                onCheckedChange = { viewModel.setCallAutoAnswer(it) }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Android will still show its own screen-capture permission prompt for screenshot/screen " +
                    "sharing each session — that cannot be bypassed. Camera/microphone indicators are " +
                    "shown by Android. You can turn any of these off anytime.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SectionCard {
            Text("Background connection", fontWeight = FontWeight.SemiBold)
            SettingToggleRow(
                title = "Background connection",
                subtitle = if (backgroundConnection) {
                    "ON — parent requests arrive instantly, even with the screen off. " +
                        "A minimal silent \"Guardian\" notification stays visible (Android requires it)."
                } else {
                    "OFF — requests only arrive when Guardian is open, plus a check about " +
                        "every 15 minutes. Screen-off instant features (flashlight, call wake-up, " +
                        "screenshot request) won't work until the app is opened."
                },
                checked = backgroundConnection,
                onCheckedChange = { viewModel.setBackgroundConnection(it) }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "For reliable screen-off requests, also allow Guardian to ignore battery " +
                    "optimizations and allow full-screen notifications (so calls/requests can " +
                    "wake the phone). The phone will wake up for camera/screenshot — Android " +
                    "must show its own permission/camera screen, and unlock may be needed.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Allow ignoring battery optimizations",
                onClick = {
                    try {
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                android.net.Uri.parse("package:" + context.packageName)
                            )
                        )
                    } catch (e: Exception) {
                        localMessage = "Could not open battery settings on this phone."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Allow full-screen notifications",
                    onClick = {
                        try {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    android.net.Uri.parse("package:" + context.packageName)
                                )
                            )
                        } catch (e: Exception) {
                            localMessage = "Could not open full-screen notification settings."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        SectionCard {
            Text("Sharing", fontWeight = FontWeight.SemiBold)
            SettingToggleRow(
                title = "Location sharing",
                subtitle = if (locationSharing) "ON — your parent can see shared locations" else "OFF — nothing is shared",
                checked = locationSharing,
                onCheckedChange = { viewModel.setLocationSharing(it) }
            )
            if (isSharingScreen) {
                PremiumButton(
                    text = "Stop screen sharing now",
                    onClick = { ScreenShareService.stop(context) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text("Screen sharing is off.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SectionCard {
            Text("App", fontWeight = FontWeight.SemiBold)
            SettingToggleRow(
                title = "Dark mode",
                subtitle = "Premium dark theme (light mode also supported)",
                checked = darkMode,
                onCheckedChange = { viewModel.setDarkMode(it) }
            )
            SettingToggleRow(
                title = "Notifications",
                subtitle = "Safety reminders and Guardian alerts",
                checked = notifications,
                onCheckedChange = { viewModel.setNotifications(it) }
            )
            SettingToggleRow(
                title = "Biometric vault unlock",
                subtitle = "Use fingerprint/face for your personal vault",
                checked = biometric,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        val activity = context as? FragmentActivity
                        if (activity == null || !BiometricHelper.isAvailable(activity)) {
                            localMessage = "Biometrics are not available or not enrolled on this device."
                        } else {
                            BiometricHelper.authenticate(
                                activity, "Enable biometric unlock", "Confirm it is you",
                                onSuccess = {
                                    viewModel.setBiometric(true)
                                    localMessage = "Biometric unlock enabled."
                                },
                                onError = { localMessage = it }
                            )
                        }
                    } else {
                        viewModel.setBiometric(false)
                    }
                }
            )
        }
        SecondaryButton(
            text = "Connection & sync",
            onClick = { navigate(ChildRoutes.CONNECTION) },
            modifier = Modifier.fillMaxWidth()
        )
        SecondaryButton(
            text = "Privacy policy",
            onClick = { navigate(ChildRoutes.PRIVACY) },
            modifier = Modifier.fillMaxWidth()
        )
        SecondaryButton(
            text = "Terms of service",
            onClick = { navigate(ChildRoutes.TERMS) },
            modifier = Modifier.fillMaxWidth()
        )
        SecondaryButton(
            text = "Switch mode (Parent / Child)",
            onClick = { showSwitchMode = true },
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Guardian version 1.2.0 (Child mode) • ${viewModel.firebaseStatus}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.LocationOn, contentDescription = null, tint = GuardianColors.Accent)
            Spacer(Modifier.width(8.dp))
            Text(
                "You are always in control of sharing on this phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Link, contentDescription = null, tint = GuardianColors.Accent)
            Spacer(Modifier.width(8.dp))
            Text(
                "Pairing needed approval from you and your parent.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showSwitchMode) {
        ConfirmationDialog(
            title = "Switch mode?",
            message = "This phone will go back to the mode chooser. Pairing and settings stay on this device.",
            confirmText = "Switch mode",
            onConfirm = {
                showSwitchMode = false
                scope.launch { viewModel.repository.preferences.setAppMode(null) }
            },
            onDismiss = { showSwitchMode = false }
        )
    }
    if (showDisconnect) {
        ConfirmationDialog(
            title = "Disconnect parent?",
            message = "Location sharing will turn off, this device will sign out, and it will no longer be paired. You can pair again later with a new code.",
            confirmText = "Disconnect",
            onConfirm = {
                showDisconnect = false
                viewModel.disconnectParent()
                onDisconnected()
            },
            onDismiss = { showDisconnect = false }
        )
    }
}
