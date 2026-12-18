package com.guardian.parental.child.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.guardian.core.designsystem.GuardianStrings
import com.guardian.core.designsystem.GuardianTopBar
import com.guardian.core.designsystem.PermissionStatusCard
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.SettingToggleRow
import com.guardian.core.designsystem.UsageStatisticsCard
import com.guardian.core.logic.Format
import com.guardian.core.security.BiometricHelper
import com.guardian.core.ui.LegalScreen
import com.guardian.core.ui.MessagesScreen
import com.guardian.core.ui.PRIVACY_POLICY_TEXT
import com.guardian.core.ui.SplashScreen
import com.guardian.core.ui.TERMS_TEXT
import com.guardian.core.ui.VaultScreen
import com.guardian.core.device.DeviceActions
import com.guardian.parental.child.service.CameraCaptureService
import com.guardian.parental.child.service.ChildCommandBridge
import com.guardian.parental.child.service.ChildLockState
import com.guardian.parental.child.service.FilterVpnService
import com.guardian.parental.child.service.ScreenShareService
import com.guardian.parental.child.viewmodel.ChildViewModel
import com.guardian.parental.ui.ProfileAvatar
import com.guardian.parental.ui.greetingForHour
import com.guardian.parental.ui.rememberProfilePhotoPicker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ChildRoutes {
    const val SPLASH = "splash"
    const val SETUP = "setup"
    const val HOME = "home"
    const val MESSAGES = "messages"
    const val VAULT = "vault"
    const val SETTINGS = "settings"
    const val CALL = "call"
    const val PRIVACY = "privacy"
    const val TERMS = "terms"
    const val CHECKLIST = "setup_checklist"
}

private val bottomRoutes = listOf(
    ChildRoutes.HOME, ChildRoutes.MESSAGES, ChildRoutes.VAULT, ChildRoutes.SETTINGS
)

/** Localized string with English fallback (unknown keys never leak to UI). */
private fun tr(lang: String, key: String, fallback: String): String =
    GuardianStrings.t(lang, key).takeIf { it.isNotBlank() && it != key } ?: fallback

@Composable
private fun StatusPill(text: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        Modifier.background(color.copy(alpha = 0.15f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = color, style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ChoicePill(text: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.primaryContainer
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onPrimaryContainer
    BoxPill(text, bg, fg, onClick)
}

@Composable
private fun BoxPill(
    text: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    androidx.compose.foundation.layout.Box(
        Modifier.background(bg, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, color = fg, fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium)
    }
}

private fun hasMicPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

private fun approvalIcon(type: String): ImageVector = when (type) {
    "PHOTO_REQUEST" -> Icons.Filled.CameraAlt
    "VIDEO_REQUEST" -> Icons.Filled.Videocam
    "CALL_REQUEST", "CALL", "DIAL_REQUEST" -> Icons.Filled.Call
    "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "FLASHLIGHT_TOGGLE" -> Icons.Filled.FlashlightOn
    "GALLERY_SYNC", "GALLERY_DOWNLOAD" -> Icons.Filled.PhotoLibrary
    else -> Icons.Filled.Shield
}

/** Short label only (v1.5.0) — no explanatory paragraphs in child UI. */
private fun approvalExplanation(command: RemoteCommand): String = when (command.type) {
    "SCREENSHOT_REQUEST" -> "Screenshot"
    "PHOTO_REQUEST" -> "Photo (${command.payload.trim().lowercase().takeIf { it == "front" } ?: "back"} camera)"
    "VIDEO_REQUEST" -> "Video (${command.payload.trim().lowercase().takeIf { it == "front" } ?: "back"} camera)"
    "SCREEN_SHARE_REQUEST", "SCREEN_SHARE" -> "Screen share"
    "CALL_REQUEST", "CALL" -> "Voice call"
    "DIAL_REQUEST" -> "Call ${command.payload}"
    "FLASHLIGHT_ON", "FLASHLIGHT_OFF", "FLASHLIGHT_TOGGLE" -> "Flashlight"
    "OPEN_APP" -> {
        val label = command.payload.split("|").getOrNull(1)?.ifBlank { null }
            ?: command.payload.substringBefore("|")
        "Open $label + screen share"
    }
    "GALLERY_SYNC" -> "Gallery index"
    "GALLERY_DOWNLOAD" -> "Gallery file"
    else -> "Parent request"
}

/** Share-audio mode from a SCREEN_SHARE or OPEN_APP payload. */
private fun shareAudioMode(payload: String): String {
    val parts = payload.split("|").map { it.trim().lowercase() }
    return when {
        "mic" in parts -> "mic"
        "both" in parts -> "both"
        "none" in parts || "noaudio" in parts -> "none"
        else -> "playback"
    }
}

@Composable
fun ChildApp(viewModel: ChildViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val pairedParent by viewModel.pairedParentName.collectAsStateWithLifecycle()
    val lockState by viewModel.lockState.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val pendingApprovals by viewModel.pendingApprovals.collectAsStateWithLifecycle()
    val locked = lockState != null && !pairedParent.isNullOrBlank()
    val autoAction by viewModel.autoAction.collectAsStateWithLifecycle()
    val approvedAction by viewModel.approvedAction.collectAsStateWithLifecycle()
    val filterConsentPrompt by viewModel.filterConsentPrompt.collectAsStateWithLifecycle()
    // Approval dialog dismissed with "later": stays in the Home inbox.
    var dialogLaterFor by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Command currently going through a system launcher (consent/camera/mic).
    var activeCommand by remember { mutableStateOf<RemoteCommand?>(null) }
    var projectionMode by remember { mutableStateOf<String?>(null) } // screenshot | share | open_app
    var projectionAutoApproved by remember { mutableStateOf(false) }
    var cameraPermissionCommand by remember { mutableStateOf<RemoteCommand?>(null) }
    var cameraPermissionAutoApproved by remember { mutableStateOf(false) }

    // Tell the service dispatcher whether this UI can actually launch the
    // camera/consent screens right now. Without this, commands were
    // delegated to a backgrounded UI and silently never captured.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME ->
                    ChildCommandBridge.uiForeground = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY ->
                    ChildCommandBridge.uiForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            ChildCommandBridge.uiForeground = false
        }
    }

    // Website-filter VPN consent, launched from the one-time in-app
    // prompt when the parent turns the filter on remotely.
    val filterConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onFilterVpnConsentGranted()
        } else {
            viewModel.dismissFilterConsentPrompt()
            viewModel.setStatusMessage(
                "VPN permission was not granted, so the website filter " +
                    "is not running. You can grant it in Settings."
            )
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val command = activeCommand
        val mode = projectionMode
        val autoApproved = projectionAutoApproved
        activeCommand = null
        projectionMode = null
        projectionAutoApproved = false
        if (command != null) {
            val granted = result.resultCode == Activity.RESULT_OK && result.data != null
            when (mode) {
                "screenshot" -> {
                    if (granted) {
                        ScreenShareService.startScreenshot(
                            context, result.resultCode, result.data!!,
                            command.remoteId, autoApproved = autoApproved
                        )
                    } else {
                        viewModel.reportResult(
                            command, "Failed",
                            resultText = "Declined/cancelled on child device."
                        )
                    }
                }
                "open_app" -> {
                    // Live share first (so the parent sees the app open),
                    // then launch the app. Consent declined: app still
                    // opens, result says sharing did not start.
                    val parts = command.payload.split("|")
                    val packageName = parts.getOrNull(0)?.trim().orEmpty()
                    val label = parts.getOrNull(1)?.trim()?.ifBlank { packageName }
                        ?: packageName
                    if (granted) {
                        ScreenShareService.start(
                            context, result.resultCode, result.data!!,
                            autoApproved = autoApproved,
                            audioMode = shareAudioMode(command.payload)
                        )
                    }
                    val openResult = if (packageName.isBlank()) {
                        "No app was specified."
                    } else {
                        DeviceActions.openApp(context, packageName, label)
                    }
                    viewModel.reportResult(
                        command, "Completed",
                        resultText = openResult + if (granted) {
                            " Screen sharing started; parent can see it live."
                        } else {
                            " Screen sharing was declined on the child device."
                        }
                    )
                }
                else -> {
                    if (granted) {
                        ScreenShareService.start(
                            context, result.resultCode, result.data!!,
                            autoApproved = autoApproved,
                            audioMode = shareAudioMode(command.payload)
                        )
                        viewModel.reportResult(
                            command, "Completed",
                            resultText = "Screen sharing started on child device."
                        )
                    } else {
                        viewModel.reportResult(
                            command, "Failed",
                            resultText = "Declined/cancelled on child device."
                        )
                    }
                }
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

    /** Background capture service: no preview/countdown/full-screen UI. */
    fun startCaptureService(command: RemoteCommand, autoApproved: Boolean) {
        val facing = command.payload.trim().lowercase()
            .takeIf { it == "front" || it == "back" } ?: "back"
        val started = CameraCaptureService.start(
            context, command.remoteId,
            isVideo = command.type == "VIDEO_REQUEST",
            facing = facing, autoApproved = autoApproved,
            retried = true
        )
        if (!started) {
            viewModel.reportResult(
                command, "Failed",
                resultText = "Camera could not start on the child device."
            )
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val command = cameraPermissionCommand
        val autoApproved = cameraPermissionAutoApproved
        cameraPermissionCommand = null
        cameraPermissionAutoApproved = false
        if (command != null) {
            if (granted) {
                startCaptureService(command, autoApproved)
            } else {
                viewModel.reportResult(
                    command, "Failed",
                    resultText = "Camera permission denied on the child device."
                )
            }
        }
    }

    /**
     * Runs a capture/share/open-app/call command (v1.5.0).
     * Photo/video: background capture service (facing from payload
     * "front"/"back"), no preview/countdown/full-screen UI.
     * Screenshot/share/open-app+share: Android MediaProjection consent
     * only, then minimal-notification service. OPEN_APP opens the app
     * and starts live sharing (already sharing / "noshare" = open only).
     */
    fun startCommandFlow(command: RemoteCommand, autoApproved: Boolean = false) {
        val busy = activeCommand ?: cameraPermissionCommand
        if (busy != null && busy.remoteId != command.remoteId &&
            command.type in setOf(
                "SCREENSHOT_REQUEST", "SCREEN_SHARE_REQUEST", "SCREEN_SHARE", "OPEN_APP"
            )
        ) {
            viewModel.reportResult(
                command, "Failed",
                resultText = "Another capture was already in progress on " +
                    "the child device. Please try again in a moment."
            )
            return
        }
        if (command.type in setOf(
                "SCREENSHOT_REQUEST", "PHOTO_REQUEST", "VIDEO_REQUEST"
            ) && !autoApproved
        ) {
            viewModel.reportResult(command, "Processing")
            viewModel.watchMediaCommand(command)
        }
        try {
            when (command.type) {
                "SCREENSHOT_REQUEST", "SCREEN_SHARE_REQUEST", "SCREEN_SHARE" -> {
                    activeCommand = command
                    projectionAutoApproved = autoApproved
                    projectionMode = if (command.type == "SCREENSHOT_REQUEST") "screenshot" else "share"
                    val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                        as MediaProjectionManager
                    mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
                }
                "OPEN_APP" -> {
                    val shareWanted = command.payload.split("|")
                        .none { it.trim().equals("noshare", ignoreCase = true) }
                    if (!shareWanted || ScreenShareService.isSharing.value) {
                        viewModel.executeApprovedCommand(command)
                    } else {
                        activeCommand = command
                        projectionAutoApproved = autoApproved
                        projectionMode = "open_app"
                        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                            as MediaProjectionManager
                        mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
                    }
                }
                "PHOTO_REQUEST", "VIDEO_REQUEST" -> {
                    if (hasCameraPermission(context)) {
                        startCaptureService(command, autoApproved)
                    } else {
                        cameraPermissionCommand = command
                        cameraPermissionAutoApproved = autoApproved
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
                "DIAL_REQUEST" -> {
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
            projectionMode = null
            projectionAutoApproved = false
            viewModel.reportResult(
                command, "Failed",
                resultText = "Could not start on child device: ${e.message ?: "unknown error"}."
            )
        }
    }

    // Standing-consent auto path: no dialog/notification; Android
    // consent prompt only where Android requires it.
    LaunchedEffect(autoAction) {
        val command = autoAction ?: return@LaunchedEffect
        viewModel.consumeAutoAction()
        val ageMillis = System.currentTimeMillis() - command.createdAtMillis
        if (command.createdAtMillis > 0 && ageMillis > 5 * 60 * 1000L) {
            // The phone was not opened in time; do not suddenly open the
            // camera minutes later for an old request.
            viewModel.reportResult(
                command, "Failed",
                resultText = "Request expired on the child device (Safenest " +
                    "was not opened within 5 minutes). Please send it again."
            )
            return@LaunchedEffect
        }
        startCommandFlow(command, autoApproved = true)
    }

    // Approved from the Home Approvals inbox: run the same flow as the
    // dialog's Approve button.
    LaunchedEffect(approvedAction) {
        val command = approvedAction ?: return@LaunchedEffect
        viewModel.consumeApprovedAction()
        startCommandFlow(command)
    }

    Scaffold(
        bottomBar = {
            if (currentRoute in bottomRoutes && !(locked && currentRoute == ChildRoutes.HOME)) {
                val itemColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    Modifier
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                NavigationBar(
                    modifier = Modifier.clip(RoundedCornerShape(24.dp)),
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.HOME,
                        onClick = { navController.navigateTopLevel(ChildRoutes.HOME) },
                        icon = {
                            BadgedBox(badge = {
                                if (pendingApprovals.isNotEmpty()) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                    ) { Text(pendingApprovals.size.toString()) }
                                }
                            }) {
                                Icon(Icons.Filled.Home, contentDescription = "Home")
                            }
                        },
                        label = { Text(tr(language, "nav_home", "Home")) },
                        colors = itemColors
                    )
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.MESSAGES,
                        onClick = { navController.navigateTopLevel(ChildRoutes.MESSAGES) },
                        icon = { Icon(Icons.Filled.Send, contentDescription = "Messages") },
                        label = { Text(tr(language, "nav_messages", "Messages")) },
                        colors = itemColors
                    )
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.VAULT,
                        onClick = { navController.navigateTopLevel(ChildRoutes.VAULT) },
                        icon = { Icon(Icons.Filled.Lock, contentDescription = "Vault") },
                        label = { Text("Vault") },
                        colors = itemColors
                    )
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.SETTINGS,
                        onClick = { navController.navigateTopLevel(ChildRoutes.SETTINGS) },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                        label = { Text(tr(language, "nav_settings", "Settings")) },
                        colors = itemColors
                    )
                }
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
            composable(ChildRoutes.CHECKLIST) {
                SetupChecklistScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(ChildRoutes.SETUP) {
                SetupScreen(
                    viewModel = viewModel,
                    onOpenChecklist = { navController.navigate(ChildRoutes.CHECKLIST) },
                    onPaired = {
                        navController.navigate(ChildRoutes.HOME) {
                            popUpTo(ChildRoutes.SETUP) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(ChildRoutes.HOME) {
                val lock = lockState
                if (lock != null && !pairedParent.isNullOrBlank()) {
                    ChildLockScreen(
                        viewModel = viewModel,
                        lock = lock,
                        navigate = { navController.navigate(it) }
                    )
                } else {
                    ChildHomeScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
                }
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

    // Approval dialog at the root: visible on any screen while Safenest
    // is open, never auto-executed. Dismissing (back / tap outside)
    // keeps it in the Home Approvals inbox — it does not decline.
    val pending = pendingApprovals.firstOrNull {
        (it.remoteId.ifBlank { it.type }) !in dialogLaterFor
    }
    if (pending != null) {
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = {
                dialogLaterFor = dialogLaterFor + pending.remoteId.ifBlank { pending.type }
            },
            icon = { Icon(approvalIcon(pending.type), contentDescription = null) },
            title = { Text(ChildViewModel.approvalTitle(pending.type)) },
            text = { Text(approvalExplanation(pending)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearPendingApproval(pending)
                    startCommandFlow(pending)
                }) { Text(if (pending.type == "DIAL_REQUEST") "Call" else "Approve") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.denyApproval(pending) }) {
                    Text(if (pending.type == "DIAL_REQUEST") "Decline" else "Deny")
                }
            }
        )
    }

    // One-time prompt: parent turned the website filter on remotely but
    // Android VPN consent is still missing on this phone.
    if (filterConsentPrompt && !FilterVpnService.isRunning) {
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { viewModel.dismissFilterConsentPrompt() },
            icon = { Icon(Icons.Filled.Shield, contentDescription = null) },
            title = { Text("Website filter") },
            text = { Text("VPN permission needed") },
            confirmButton = {
                TextButton(onClick = {
                    val consentIntent = VpnService.prepare(context)
                    if (consentIntent == null) {
                        viewModel.onFilterVpnConsentGranted()
                    } else {
                        filterConsentLauncher.launch(consentIntent)
                    }
                }) { Text("Grant") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissFilterConsentPrompt() }) {
                    Text("Later")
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


/**
 * Bedtime / study lock screen (v1.3.0). Shown instead of Home while a
 * parent-set schedule window is active. Honest limit, labelled on screen:
 * this locks Safenest itself and reminds the child — without device-owner
 * mode Safenest cannot block other apps, and it never pretends to.
 * Contacting the parent, SOS and emergency dialling always stay available.
 */
@Composable
fun ChildLockScreen(viewModel: ChildViewModel, lock: ChildLockState, navigate: (String) -> Unit) {
    val context = LocalContext.current
    val parentName by viewModel.pairedParentName.collectAsStateWithLifecycle()
    val parentPhone by viewModel.parentPhone.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    var showSosConfirm by remember { mutableStateOf(false) }
    val isBedtime = lock.kind == "bedtime"

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(32.dp))
        GuardianLogo(sizeDp = 88)
        Icon(
            if (isBedtime) Icons.Filled.Bedtime else Icons.Filled.MenuBook,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            if (isBedtime) tr(language, "child_bedtime", "Bedtime") else "Study time",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        StatusPill(
            "Until ${lock.window.endsAtLabel()} • ${lock.window.label()}",
            MaterialTheme.colorScheme.primary
        )
        if (statusMessage != null) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(statusMessage!!, Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { viewModel.clearStatusMessage() }) { Text("Dismiss") }
                }
            }
        }
        PremiumButton(
            text = tr(language, "child_call_parent", "Call parent"),
            onClick = { navigate(ChildRoutes.CALL) },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Filled.Call
        )
        SecondaryButton(
            text = tr(language, "child_message_parent", "Message parent"),
            onClick = { navigate(ChildRoutes.MESSAGES) },
            modifier = Modifier.fillMaxWidth()
        )
        if (!parentPhone.isNullOrBlank()) {
            SecondaryButton(
                text = "Dial ${parentName ?: "parent"} ($parentPhone)",
                onClick = {
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(parentPhone)))
                        )
                    } catch (e: Exception) {
                        viewModel.setStatusMessage("Could not open the dialer on this phone.")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        SecondaryButton(
            text = "Request unlock",
            onClick = { viewModel.requestUnlock() },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { showSosConfirm = true },
            modifier = Modifier.fillMaxWidth().height(60.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            )
        ) {
            Text("🆘 SOS — I need help", fontWeight = FontWeight.Bold)
        }
        SecondaryButton(
            text = "Emergency call (112)",
            onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))
                } catch (e: Exception) {
                    viewModel.setStatusMessage("Could not open the dialer on this phone.")
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (showSosConfirm) {
        ConfirmationDialog(
            title = "Send SOS?",
            message = "Send SOS to ${parentName ?: "parent"}?",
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
fun SetupScreen(
    viewModel: ChildViewModel,
    onPaired: () -> Unit,
    onOpenChecklist: () -> Unit = {}
) {
    val context = LocalContext.current
    val pairingLink by viewModel.pairingLink.collectAsStateWithLifecycle()
    var code by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    // Connected automatically once the parent app approves the request.
    LaunchedEffect(pairingLink.connected) {
        if (pairingLink.connected) onPaired()
    }

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        GuardianLogo(sizeDp = 88)
        Text("SAFENEST", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Parent email + code", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (pairingLink.waiting) {
            SectionCard {
                Text("Waiting…", fontWeight = FontWeight.SemiBold)
            }
        }
        if (pairingLink.revoked) {
            ErrorState("Disconnected. Pair again.")
        }
        if (message != null) {
            if (isError) ErrorState(message!!) else SectionCard { Text(message!!) }
        }
        OutlinedTextField(
            shape = RoundedCornerShape(18.dp),
            value = email, onValueChange = { email = it },
            label = { Text("Parent's email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedTextField(
            shape = RoundedCornerShape(18.dp),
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
                            message = "QR scanned. Check the email and code, then connect."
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
            text = if (busy) "Connecting…" else "Connect",
            onClick = {
                busy = true
                viewModel.pairWithParent(email, code) { success, text ->
                    busy = false
                    message = text
                    isError = !success
                    // Navigation happens via pairingLink.connected above.
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            icon = Icons.Filled.Check
        )
        SecondaryButton(
            text = "Setup checklist (permissions)",
            onClick = onOpenChecklist,
            modifier = Modifier.fillMaxWidth()
        )
        // Wrong mode? Leave freely while not paired — no data clearing.
        var showSwitchModeSetup by remember { mutableStateOf(false) }
        SecondaryButton(
            text = "Switch mode (Parent / Child)",
            onClick = { showSwitchModeSetup = true },
            modifier = Modifier.fillMaxWidth()
        )
        if (showSwitchModeSetup) {
            SwitchModeDialog(
                viewModel = viewModel,
                onDismiss = { showSwitchModeSetup = false },
                onMessage = { message = it }
            )
        }
    }
}

@Composable
private fun SignInCard(viewModel: ChildViewModel) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    SectionCard {
        Text("Finish connecting", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            shape = RoundedCornerShape(18.dp),
            value = email, onValueChange = { email = it },
            label = { Text("Parent's email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            shape = RoundedCornerShape(18.dp),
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
private fun RuleRow(icon: ImageVector, title: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ChildHomeScreen(viewModel: ChildViewModel, navigate: (String) -> Unit) {
    val context = LocalContext.current
    val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
    val parentName by viewModel.pairedParentName.collectAsStateWithLifecycle()
    val parentPhoto by viewModel.pairedParentPhoto.collectAsStateWithLifecycle()
    val childName by viewModel.childProfileName.collectAsStateWithLifecycle()
    val childPhoto by viewModel.childProfilePhoto.collectAsStateWithLifecycle()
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
    val ruleConfig by viewModel.ruleConfig.collectAsStateWithLifecycle()
    val blockedAppsInUse by viewModel.blockedAppsInUse.collectAsStateWithLifecycle()
    val lastSync by viewModel.lastSyncMillis.collectAsStateWithLifecycle()
    val pendingSync by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val parentPhone by viewModel.parentPhone.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val filterVpnEnabled by viewModel.filterVpnEnabled.collectAsStateWithLifecycle()
    val pendingApprovals by viewModel.pendingApprovals.collectAsStateWithLifecycle()
    var localMessage by remember { mutableStateOf<String?>(null) }
    var filterRunning by remember { mutableStateOf(FilterVpnService.isRunning) }
    LaunchedEffect(Unit) {
        while (true) {
            filterRunning = FilterVpnService.isRunning
            delay(1000)
        }
    }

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
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(
                    childName?.takeIf { it.isNotBlank() }
                        ?: tr(language, "child_home_title", "My Safenest"),
                    childPhoto, sizeDp = 52
                )
                Spacer(Modifier.width(12.dp))
                GuardianLogo(sizeDp = 40)
                Spacer(Modifier.weight(1f))
                StatusPill(
                    if (remotePaused) "PAUSED" else "PROTECTED",
                    if (remotePaused) GuardianColors.Warning else GuardianColors.Success
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                childName?.takeIf { it.isNotBlank() }
                    ?: tr(language, "child_home_title", "My Safenest"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                greetingForHour(language),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(parentName, parentPhoto, sizeDp = 36)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${tr(language, "child_connected_to", "Connected to")} " +
                            (parentName ?: tr(language, "child_not_connected", "Not connected yet")),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                ConnectionIndicator(
                    when {
                        info?.isOnline != true -> DeviceConnectionStatus.OFFLINE
                        pendingSync > 0 -> DeviceConnectionStatus.SYNCING
                        else -> DeviceConnectionStatus.ONLINE
                    }
                )
            }
        }

        // Always-visible way out of Child mode (never trapped, never
        // needs clearing app data). Unpaired: free. Paired: parent code.
        var showSwitchModeHome by remember { mutableStateOf(false) }
        SecondaryButton(
            text = "Switch mode (Parent / Child)",
            onClick = { showSwitchModeHome = true },
            modifier = Modifier.fillMaxWidth()
        )
        if (showSwitchModeHome) {
            SwitchModeDialog(
                viewModel = viewModel,
                onDismiss = { showSwitchModeHome = false },
                onMessage = { localMessage = it }
            )
        }

        if (locationSharing || isSharingScreen || remotePaused || gallerySharing) {
            Row(
                Modifier.fillMaxWidth()
                    .background(GuardianColors.Warning.copy(alpha = 0.18f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = GuardianColors.Warning)
                Spacer(Modifier.width(8.dp))
                Text(
                    listOfNotNull(
                        if (remotePaused) "Paused" else null,
                        if (locationSharing) "Location ON" else null,
                        if (gallerySharing) "Gallery ON" else null,
                        if (isSharingScreen) "Screen sharing ON" else null
                    ).joinToString(" • "),
                    color = GuardianColors.Warning,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (blockedAppsInUse.isNotEmpty()) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Block, contentDescription = null,
                        tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Time to stop: ${blockedAppsInUse.joinToString(", ")}",
                            fontWeight = FontWeight.Bold)
                    }
                }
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

        // Approvals inbox: in-app only, no system notifications.
        if (pendingApprovals.isNotEmpty()) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Approvals",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    StatusPill("${pendingApprovals.size} waiting", GuardianColors.Warning)
                }
                pendingApprovals.forEach { command ->
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(approvalIcon(command.type), contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                ChildViewModel.approvalTitle(command.type),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                approvalExplanation(command),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PremiumButton(
                            text = if (command.type == "DIAL_REQUEST") "Call" else "Approve",
                            onClick = { viewModel.approveFromInbox(command) },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Decline",
                            onClick = { viewModel.denyApproval(command) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Button(
            onClick = { showSosConfirm = true },
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            )
        ) {
            Text("🆘 ${tr(language, "child_sos", "SOS")} — I need help",
                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }

        SectionCard {
            Text("Today's rules", fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            RuleRow(
                Icons.Filled.Timer, tr(language, "child_daily_limit", "Daily limit"),
                Format.durationMinutes(dailyLimit.toLong()) +
                    if (ruleConfig.extraMinutes > 0)
                        " + ${ruleConfig.extraMinutes} extra min" else ""
            )
            RuleRow(
                Icons.Filled.Bedtime, tr(language, "child_bedtime", "Bedtime"),
                ruleConfig.bedtimeWindow?.label() ?: "from $bedtime"
            )
            RuleRow(
                Icons.Filled.MenuBook, "Study time",
                ruleConfig.studyWindow?.label() ?: "Not set"
            )
            if (ruleConfig.breakWindow != null) {
                RuleRow(Icons.Filled.Timer, "Break time", ruleConfig.breakWindow!!.label())
            }
            RuleRow(
                Icons.Filled.WifiOff, "Internet",
                if (ruleConfig.internetPaused) {
                    if (filterRunning) "Paused by parent"
                    else "Paused — needs filter on"
                } else "On"
            )
            RuleRow(
                Icons.Filled.Shield, "Website filter",
                when {
                    filterRunning -> "On"
                    filterVpnEnabled -> "Needs VPN permission"
                    else -> "Off"
                }
            )
            if (ruleConfig.appBlocks.isNotEmpty()) {
                RuleRow(
                    Icons.Filled.Block, "Blocked apps",
                    "${ruleConfig.appBlocks.size} app(s) on a schedule (reminder only)"
                )
            }
            if (ruleConfig.geofences.isNotEmpty()) {
                RuleRow(
                    Icons.Filled.LocationOn, "Places",
                    ruleConfig.geofences.joinToString(", ") { it.name } +
                        if (locationSharing) "" else " (needs location sharing on)"
                )
            }
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null,
                    tint = GuardianColors.Warning)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("My rewards", fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${ruleConfig.rewardPoints} points" +
                            if (ruleConfig.extraMinutes > 0)
                                " • ${ruleConfig.extraMinutes} extra minutes earned" else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill("${ruleConfig.rewardPoints} ⭐", GuardianColors.Warning)
            }
            Spacer(Modifier.height(12.dp))
            if (ruleConfig.rewardRedeemMinutes > 0) {
                Text(
                    "Waiting: ${ruleConfig.rewardRedeemMinutes} min",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryButton(
                        text = "Redeem 15 min",
                        onClick = { viewModel.redeemReward(15) },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        text = "Redeem 30 min",
                        onClick = { viewModel.redeemReward(30) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        UsageStatisticsCard(
            title = "Screen time today",
            usedMinutes = todayMinutes,
            limitMinutes = dailyLimit.toLong()
        )
        Text(
            tr(language, "child_request_time", "Request more time"),
            fontWeight = FontWeight.SemiBold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton(
                text = "+15 min",
                onClick = { viewModel.requestMoreTime(15) },
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "+30 min",
                onClick = { viewModel.requestMoreTime(30) },
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = tr(language, "child_message_parent", "Message parent"),
                onClick = { navigate(ChildRoutes.MESSAGES) },
                modifier = Modifier.weight(1f)
            )
        }

        SectionCard {
            SettingToggleRow(
                title = "Share my location",
                subtitle = "",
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
                subtitle = "",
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
                if (!mediaPermission) "Permission needed"
                else if (gallerySharing) "Sharing ON" else "Sharing OFF",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (galleryItems.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "${galleryItems.size} items",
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
                if (isSharingScreen) "ON" else "OFF",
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

        SectionCard {
            Text("Contact parent", fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            PremiumButton(
                text = tr(language, "child_call_parent", "Call parent"),
                onClick = { startCallWithMic() },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Call
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SecondaryButton(
                    text = tr(language, "child_message_parent", "Message parent"),
                    onClick = { navigate(ChildRoutes.MESSAGES) },
                    modifier = Modifier.weight(1f)
                )
                SecondaryButton(
                    text = "Call screen",
                    onClick = { navigate(ChildRoutes.CALL) },
                    modifier = Modifier.weight(1f)
                )
            }
            if (!parentPhone.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Dial ${parentName ?: "parent"} ($parentPhone)",
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(parentPhone)))
                            )
                        } catch (e: Exception) {
                            viewModel.setStatusMessage("Could not open the dialer on this phone.")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Text(tr(language, "child_safety_rules", "Safety rules"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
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
                            Text(
                                if (rule.enabled) "On" else "Off",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        Text(tr(language, "child_permissions", "Permissions"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        SecondaryButton(
            text = "Setup checklist — check everything",
            onClick = { navigate(ChildRoutes.CHECKLIST) },
            modifier = Modifier.fillMaxWidth()
        )
        PermissionStatusCard(
            title = "Location",
            description = "",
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
            description = "",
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
            description = "",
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
            description = "",
            granted = viewModel.hasUsageAccess,
            onRequest = {
                try {
                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                } catch (e: Exception) {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
        )
    }

    if (showSosConfirm) {
        ConfirmationDialog(
            title = "Send SOS?",
            message = "Send SOS to ${parentName ?: "parent"}?",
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
        GuardianTopBar(title = "Safenest call", onBack = onBack)
        Column(
            Modifier.fillMaxSize().padding(20.dp),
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
            if (callState.message.isNotBlank()) {
                Text(callState.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
    val parentPhoto by viewModel.pairedParentPhoto.collectAsStateWithLifecycle()
    val childName by viewModel.childProfileName.collectAsStateWithLifecycle()
    val childPhoto by viewModel.childProfilePhoto.collectAsStateWithLifecycle()
    var nameDraft by remember(childName) { mutableStateOf(childName ?: "") }
    var photoDraft by remember(childPhoto) { mutableStateOf(childPhoto) }
    val pickProfilePhoto = rememberProfilePhotoPicker { photoDraft = it }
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
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val soundEnabled by viewModel.soundEnabled.collectAsStateWithLifecycle()
    val vibrationEnabled by viewModel.vibrationEnabled.collectAsStateWithLifecycle()
    val filterVpnEnabled by viewModel.filterVpnEnabled.collectAsStateWithLifecycle()
    val filterError by viewModel.filterError.collectAsStateWithLifecycle()
    val locationHistoryEnabled by viewModel.locationHistoryEnabled.collectAsStateWithLifecycle()
    val ruleConfig by viewModel.ruleConfig.collectAsStateWithLifecycle()
    var localMessage by remember { mutableStateOf<String?>(null) }
    var filterRunning by remember { mutableStateOf(FilterVpnService.isRunning) }
    LaunchedEffect(Unit) {
        while (true) {
            filterRunning = FilterVpnService.isRunning
            delay(1000)
        }
    }
    val vpnConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onFilterVpnConsentGranted()
        } else {
            localMessage = "VPN permission was not granted, so the website filter stays off."
        }
    }
    var showDisconnect by remember { mutableStateOf(false) }
    var showSwitchMode by remember { mutableStateOf(false) }
    // Parent-controlled settings are locked on this phone: tapping one
    // asks for the parent PIN (disconnect code) before anything changes.
    val parentSettingsUnlocked by viewModel.parentSettingsUnlocked.collectAsStateWithLifecycle()
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pendingLockedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun lockedToggle(action: () -> Unit) {
        if (parentSettingsUnlocked) {
            action()
        } else {
            pendingLockedAction = action
            pinInput = ""
            showPinDialog = true
        }
    }

    Column(
        Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(tr(language, "settings_title", "Settings"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (localMessage != null) {
            SectionCard {
                Text(
                    localMessage!!,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
        SectionCard {
            Text("My profile", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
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
                shape = RoundedCornerShape(18.dp),
                value = nameDraft,
                onValueChange = { nameDraft = it.take(60) },
                label = { Text("My name") },
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            Spacer(Modifier.height(8.dp))
            PremiumButton(
                text = "Save profile",
                onClick = {
                    if (nameDraft.isBlank()) {
                        localMessage = "Name cannot be empty."
                    } else {
                        viewModel.saveChildProfile(nameDraft, photoDraft)
                        localMessage = "Profile saved"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        SectionCard {
            Text("Connected parent", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(parentName, parentPhoto, sizeDp = 44)
                Spacer(Modifier.width(10.dp))
                Text(parentName ?: "Not paired",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
            SettingToggleRow(
                title = "Pause all remote features",
                subtitle = "",
                checked = remotePaused,
                onCheckedChange = { value -> lockedToggle { viewModel.setRemotePaused(value) } }
            )
            SettingToggleRow(
                title = "Auto-approve screenshots",
                subtitle = "",
                checked = autoScreenshot,
                onCheckedChange = { value -> lockedToggle { viewModel.setAutoScreenshot(value) } }
            )
            SettingToggleRow(
                title = "Auto-approve photo/video",
                subtitle = "",
                checked = autoPhotoVideo,
                onCheckedChange = { value -> lockedToggle { viewModel.setAutoPhotoVideo(value) } }
            )
            SettingToggleRow(
                title = "Gallery sharing",
subtitle = "",
                checked = gallerySharing,
                onCheckedChange = { value -> lockedToggle { viewModel.setGallerySharing(value) } }
            )
            SettingToggleRow(
                title = "Flashlight control",
                subtitle = "",
                checked = flashlightControl,
                onCheckedChange = { value -> lockedToggle { viewModel.setFlashlightControl(value) } }
            )
            SettingToggleRow(
                title = "Open-app control",
                subtitle = "",
                checked = openAppControl,
                onCheckedChange = { value -> lockedToggle { viewModel.setOpenAppControl(value) } }
            )
            SettingToggleRow(
                title = "Screen-share auto-accept",
                subtitle = "",
                checked = screenShareAuto,
                onCheckedChange = { value -> lockedToggle { viewModel.setScreenShareAuto(value) } }
            )
            SettingToggleRow(
                title = "Call auto-answer",
                subtitle = "",
                checked = callAutoAnswer,
                onCheckedChange = { value -> lockedToggle { viewModel.setCallAutoAnswer(value) } }
            )
        }
        SectionCard {
            SettingToggleRow(
                title = "Background connection",
                subtitle = "",
                checked = backgroundConnection,
                onCheckedChange = { value -> lockedToggle { viewModel.setBackgroundConnection(value) } }
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = "Allow ignoring battery optimizations",
                onClick = {
                    try {
                        // List first (v1.4.2): on Realme/Oppo the
                        // per-app request opens Battery details, where
                        // "No restrictions" never sets the whitelist.
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                            )
                        )
                    } catch (e: Exception) {
                        try {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    android.net.Uri.parse("package:" + context.packageName)
                                )
                            )
                        } catch (e2: Exception) {
                            localMessage = "Could not open battery settings on this phone."
                        }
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
                subtitle = "",
                checked = locationSharing,
                onCheckedChange = { value -> lockedToggle { viewModel.setLocationSharing(value) } }
            )
            SettingToggleRow(
                title = tr(language, "settings_location_history", "Location history"),
                subtitle = "",
                checked = locationHistoryEnabled,
                onCheckedChange = { value -> lockedToggle { viewModel.setLocationHistoryEnabled(value) } }
            )
            if (isSharingScreen) {
                PremiumButton(
                    text = "Stop screen sharing",
                    onClick = { ScreenShareService.stop(context) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text("Screen sharing OFF", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SectionCard {
            SettingToggleRow(
                title = "Website filter",
                subtitle = if (filterRunning) "ON" else "OFF",
                checked = filterVpnEnabled || filterRunning,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        // Turning ON never needs the parent PIN — only
                        // Android's VPN consent. (Requiring a PIN here
                        // made the toggle impossible to turn on when no
                        // disconnect code existed yet.)
                        val consentIntent = VpnService.prepare(context)
                        if (consentIntent == null) {
                            viewModel.onFilterVpnConsentGranted()
                        } else {
                            vpnConsentLauncher.launch(consentIntent)
                        }
                    } else {
                        lockedToggle { viewModel.setFilterVpnOff() }
                    }
                }
            )
            // Desired ON but not actually running (e.g. parent enabled it
            // remotely): the switch is already on, so give a direct way
            // to grant consent / retry instead of a dead toggle.
            if ((filterVpnEnabled || filterError != null) && !filterRunning) {
                if (filterError != null) {
                    Text(
                        filterError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                }
                PremiumButton(
                    text = "Grant VPN permission",
                    onClick = {
                        val consentIntent = VpnService.prepare(context)
                        if (consentIntent == null) {
                            viewModel.onFilterVpnConsentGranted()
                        } else {
                            vpnConsentLauncher.launch(consentIntent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        SectionCard {
            Text(tr(language, "settings_theme", "Theme"), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoicePill(
                    tr(language, "settings_theme_system", "System"),
                    themeMode == "system"
                ) { viewModel.setThemeMode("system") }
                ChoicePill(
                    tr(language, "settings_theme_light", "Light"),
                    themeMode == "light"
                ) { viewModel.setThemeMode("light") }
                ChoicePill(
                    tr(language, "settings_theme_dark", "Dark"),
                    themeMode == "dark"
                ) { viewModel.setThemeMode("dark") }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Language, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(tr(language, "settings_language", "Language"),
                    fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoicePill("English", language == "en") { viewModel.setLanguage("en") }
                ChoicePill("বাংলা", language == "bn") { viewModel.setLanguage("bn") }
            }
            Spacer(Modifier.height(8.dp))
            SettingToggleRow(
                title = tr(language, "settings_notifications", "Notifications"),
                subtitle = "",
                checked = notifications,
                onCheckedChange = { viewModel.setNotifications(it) }
            )
            SettingToggleRow(
                title = tr(language, "settings_sound", "Notification sound"),
                subtitle = "",
                checked = soundEnabled,
                onCheckedChange = { viewModel.setSoundEnabled(it) }
            )
            SettingToggleRow(
                title = tr(language, "settings_vibration", "Vibration"),
                subtitle = "",
                checked = vibrationEnabled,
                onCheckedChange = { viewModel.setVibrationEnabled(it) }
            )
            SettingToggleRow(
                title = "Biometric vault unlock",
                subtitle = "",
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
        UninstallProtectionCard(viewModel)
        SecondaryButton(
            text = "Setup checklist",
            onClick = { navigate(ChildRoutes.CHECKLIST) },
            modifier = Modifier.fillMaxWidth()
        )
        SecondaryButton(
            text = "Switch mode (Parent / Child)",
            onClick = { showSwitchMode = true },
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
        Spacer(Modifier.height(8.dp))
    }

    if (showPinDialog) {
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showPinDialog = false; pendingLockedAction = null },
            title = { Text("Parent PIN needed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Parent PIN")
                    OutlinedTextField(
                        shape = RoundedCornerShape(18.dp),
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Parent PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.unlockParentSettings(pinInput) { success, text ->
                        localMessage = text
                        if (success) {
                            showPinDialog = false
                            val action = pendingLockedAction
                            pendingLockedAction = null
                            action?.invoke()
                        }
                    }
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false; pendingLockedAction = null }) {
                    Text("Cancel")
                }
            }
        )
    }
    if (showSwitchMode) {
        SwitchModeDialog(
            viewModel = viewModel,
            onDismiss = { showSwitchMode = false },
            onMessage = { localMessage = it }
        )
    }
    if (showDisconnect) {
        var disconnectPin by remember { mutableStateOf("") }
        AlertDialog(
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showDisconnect = false },
            title = { Text("Disconnect parent?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Parent disconnect code")
                    OutlinedTextField(
                        shape = RoundedCornerShape(18.dp),
                        value = disconnectPin,
                        onValueChange = { disconnectPin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Parent disconnect code") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.disconnectParent(disconnectPin) { success, text ->
                        localMessage = text
                        if (success) {
                            showDisconnect = false
                            onDisconnected()
                        }
                    }
                }) { Text("Disconnect") }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnect = false }) { Text("Cancel") }
            }
        )
    }
}


/**
 * Switch Parent/Child mode. Not paired: switches freely, no code asked.
 * Paired: parent disconnect code required (existing protection), with a
 * clear explanation. Success clears the mode, returning to the chooser
 * (which itself has a Back to the previous mode).
 */
@Composable
fun SwitchModeDialog(
    viewModel: ChildViewModel,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val isPaired by viewModel.isPaired.collectAsStateWithLifecycle()
    var switchPin by remember { mutableStateOf("") }
    AlertDialog(
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text("Switch mode?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isPaired) {
                    Text("Parent disconnect code")
                    OutlinedTextField(
                        shape = RoundedCornerShape(18.dp),
                        value = switchPin,
                        onValueChange = { switchPin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Parent disconnect code") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text("Switch mode?")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                viewModel.switchMode(if (isPaired) switchPin else "") { success, text ->
                    onMessage(text)
                    if (success) onDismiss()
                }
            }) { Text("Switch mode") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
