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
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Block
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
import androidx.compose.material.icons.filled.Link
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
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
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
import com.guardian.parental.child.service.ChildCommandBridge
import com.guardian.parental.child.service.ChildLockState
import com.guardian.parental.child.service.FilterVpnService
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
        else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant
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
    var activeCaptureFile by remember { mutableStateOf<File?>(null) }
    var projectionMode by remember { mutableStateOf<String?>(null) } // screenshot | share
    // Auto-approved photo/video going through the visible in-app camera.
    var visibleCaptureCommand by remember { mutableStateOf<RemoteCommand?>(null) }
    var cameraPermissionCommand by remember { mutableStateOf<RemoteCommand?>(null) }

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

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val command = cameraPermissionCommand
        cameraPermissionCommand = null
        if (command != null) {
            if (granted) {
                visibleCaptureCommand = command
            } else {
                viewModel.reportResult(
                    command, "Failed",
                    resultText = "Camera permission denied on the child device. " +
                        "Open Guardian Child and allow camera permission, " +
                        "then ask your parent to try again."
                )
                viewModel.setStatusMessage(
                    "Camera permission denied, so the photo/video was not taken."
                )
            }
        }
    }

    /** Opens the visible countdown camera (auto-approved photo/video). */
    fun startVisibleCapture(command: RemoteCommand) {
        if (hasCameraPermission(context)) {
            visibleCaptureCommand = command
        } else {
            cameraPermissionCommand = command
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    /**
     * Launches the UI for a capture/share/call command.
     * Auto-approved photo/video uses the visible in-app camera with a
     * 3-second countdown (photo) / ~10-second recording (video); a
     * manually approved request uses the system camera so the child
     * takes it themselves, falling back to the visible camera if no
     * system camera app can open. Screenshot/share always go through
     * Android's MediaProjection consent prompt.
     */
    fun startCommandFlow(command: RemoteCommand, autoApproved: Boolean = false) {
        // Never overwrite an in-flight capture (that lost the first
        // command silently); fail the new one visibly instead.
        val busy = activeCommand ?: visibleCaptureCommand ?: cameraPermissionCommand
        if (busy != null && busy.remoteId != command.remoteId &&
            command.type in setOf(
                "SCREENSHOT_REQUEST", "PHOTO_REQUEST", "VIDEO_REQUEST",
                "SCREEN_SHARE_REQUEST", "SCREEN_SHARE"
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
            )
        ) {
            viewModel.reportResult(command, "Processing")
            viewModel.watchMediaCommand(command)
        }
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
                    if (autoApproved) {
                        startVisibleCapture(command)
                    } else {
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
                        try {
                            if (isVideo) captureVideoLauncher.launch(uri)
                            else takePictureLauncher.launch(uri)
                        } catch (e: Exception) {
                            // No system camera app could open: fall back to
                            // the visible Guardian camera (the child already
                            // approved this request).
                            activeCommand = null
                            activeCaptureFile = null
                            startVisibleCapture(command)
                        }
                    }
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

    // Standing-consent auto path: skip our dialog, launch the visible
    // camera / Android consent prompt directly.
    LaunchedEffect(autoAction) {
        val command = autoAction ?: return@LaunchedEffect
        viewModel.consumeAutoAction()
        val ageMillis = System.currentTimeMillis() - command.createdAtMillis
        if (command.createdAtMillis > 0 && ageMillis > 5 * 60 * 1000L) {
            // The phone was not opened in time; do not suddenly open the
            // camera minutes later for an old request.
            viewModel.reportResult(
                command, "Failed",
                resultText = "Request expired on the child device (Guardian " +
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
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.HOME,
                        onClick = { navController.navigateTopLevel(ChildRoutes.HOME) },
                        icon = {
                            BadgedBox(badge = {
                                if (pendingApprovals.isNotEmpty()) {
                                    Badge { Text(pendingApprovals.size.toString()) }
                                }
                            }) {
                                Icon(Icons.Filled.Home, contentDescription = "Home")
                            }
                        },
                        label = { Text(tr(language, "nav_home", "Home")) }
                    )
                    NavigationBarItem(
                        selected = currentRoute == ChildRoutes.MESSAGES,
                        onClick = { navController.navigateTopLevel(ChildRoutes.MESSAGES) },
                        icon = { Icon(Icons.Filled.Send, contentDescription = "Messages") },
                        label = { Text(tr(language, "nav_messages", "Messages")) }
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
                        label = { Text(tr(language, "nav_settings", "Settings")) }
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

    // Visible countdown camera at the root (auto-approved photo/video,
    // or fallback when no system camera app exists).
    val captureCommand = visibleCaptureCommand
    if (captureCommand != null) {
        VisibleCameraCapture(
            isVideo = captureCommand.type == "VIDEO_REQUEST",
            onCaptured = { file ->
                visibleCaptureCommand = null
                viewModel.uploadCapture(
                    captureCommand, file,
                    if (captureCommand.type == "VIDEO_REQUEST") "video/mp4"
                    else "image/jpeg"
                )
            },
            onFailed = { message ->
                visibleCaptureCommand = null
                viewModel.reportResult(
                    captureCommand, "Failed", resultText = message
                )
                viewModel.setStatusMessage(message)
            },
            onCancelled = {
                visibleCaptureCommand = null
                viewModel.reportResult(
                    captureCommand, "Failed",
                    resultText = "Declined/cancelled on child device."
                )
                viewModel.setStatusMessage("Capture cancelled. Nothing was sent.")
            }
        )
    }

    // Approval dialog at the root: visible on any screen while Guardian
    // is open, never auto-executed. Dismissing (back / tap outside)
    // keeps it in the Home Approvals inbox — it does not decline.
    val pending = pendingApprovals.firstOrNull {
        (it.remoteId.ifBlank { it.type }) !in dialogLaterFor
    }
    if (pending != null) {
        AlertDialog(
            onDismissRequest = {
                dialogLaterFor = dialogLaterFor + pending.remoteId.ifBlank { pending.type }
            },
            icon = { Icon(approvalIcon(pending.type), contentDescription = null) },
            title = { Text(ChildViewModel.approvalTitle(pending.type)) },
            text = {
                Text(
                    approvalExplanation(pending) +
                        "\n\nNot now? Tap outside — it stays in Approvals on Home."
                )
            },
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
            onDismissRequest = { viewModel.dismissFilterConsentPrompt() },
            icon = { Icon(Icons.Filled.Shield, contentDescription = null) },
            title = { Text("Website filter") },
            text = {
                Text(
                    "Your parent turned on the website filter. Android " +
                        "needs your VPN permission before it can start. " +
                        "A \"Guardian filter on\" notification stays visible."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val consentIntent = VpnService.prepare(context)
                    if (consentIntent == null) {
                        viewModel.onFilterVpnConsentGranted()
                    } else {
                        filterConsentLauncher.launch(consentIntent)
                    }
                }) { Text("Grant VPN permission") }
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
 * this locks Guardian itself and reminds the child — without device-owner
 * mode Guardian cannot block other apps, and it never pretends to.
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
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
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
        Text(
            if (isBedtime) {
                "It's bedtime. Guardian is locked until ${lock.window.endsAtLabel()} " +
                    "so you can rest. Sleep well!"
            } else {
                "It's study time until ${lock.window.endsAtLabel()}. " +
                    "Guardian is locked so you can focus."
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            "This lock is inside Guardian and reminds you of the schedule. " +
                "Guardian cannot block other apps on this phone.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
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
            shape = RoundedCornerShape(16.dp),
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
            message = "An SOS alert with your current location will be sent to " +
                "${parentName ?: "your parent"}. If this is an emergency, also call " +
                "your parent or your local emergency number.",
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
        Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        GuardianLogo(sizeDp = 88)
        Text("GUARDIAN", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Connect with your parent. Enter your parent's email and the " +
                "6-digit code shown on their phone — no password needed. " +
                "Nothing is shared secretly: you can always see what is on.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (pairingLink.waiting) {
            SectionCard {
                Text("Waiting for your parent's phone…", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Request sent to ${pairingLink.parentEmail}. Keep Guardian open " +
                        "on both phones; this phone connects automatically. If the " +
                        "code expires, ask your parent for a new one and try again.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (pairingLink.revoked) {
            ErrorState(
                "Your parent disconnected this device. Enter a new pairing code to reconnect."
            )
        }
        if (message != null) {
            if (isError) ErrorState(message!!) else SectionCard { Text(message!!) }
        }
        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Parent's email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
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
        Text("Finish connecting (older pairing)", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "This device was paired with an older version of Guardian. Sign in once " +
                "with the parent account, or disconnect in Settings and pair again " +
                "with just the parent email and a pairing code (no password).",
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
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GuardianLogo(sizeDp = 52)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr(language, "child_home_title", "My Guardian"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Hi! You're protected",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    if (remotePaused) "PAUSED" else "PROTECTED",
                    if (remotePaused) GuardianColors.Warning else GuardianColors.Success
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Shield, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${tr(language, "child_connected_to", "Connected to")} " +
                            (parentName ?: tr(language, "child_not_connected", "Not connected yet")),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        (signedInEmail?.let { "$it • " } ?: "") +
                            "${tr(language, "dashboard_last_sync", "Last sync")}: " +
                            Format.relativeTime(lastSync, System.currentTimeMillis()) +
                            if (pendingSync > 0) " • $pendingSync waiting to sync" else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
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

        if (blockedAppsInUse.isNotEmpty()) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Block, contentDescription = null,
                        tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Time to stop: ${blockedAppsInUse.joinToString(", ")}",
                            fontWeight = FontWeight.Bold)
                        Text(
                            "This app is scheduled as blocked right now. Guardian can't " +
                                "close it for you — please put it away. Your parent was reminded too.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
            Spacer(Modifier.height(4.dp))
            Text(
                "Bedtime/study lock works inside Guardian with reminders; " +
                    "Guardian cannot block other apps on this phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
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
                    "Redeem request waiting: ${ruleConfig.rewardRedeemMinutes} extra " +
                        "minutes. Your parent needs to approve it.",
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
            title = "Screen time today (limit ${Format.durationMinutes(dailyLimit.toLong())}, bedtime $bedtime)",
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
                            Text(rule.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "Value: " +
                                    (if (rule.value.contains("\n"))
                                        "${rule.value.lines().count { it.isNotBlank() }} entries"
                                    else rule.value.take(80)) +
                                    " • ${if (rule.enabled) "On" else "Off"}",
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
            message = "An SOS alert with your current location will be sent to ${parentName ?: "your parent"}. If this is an emergency, also call your parent or your local emergency number.",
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
        Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(tr(language, "settings_title", "Settings"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (localMessage != null) {
            SectionCard { Text(localMessage!!, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        SectionCard {
            Text("Connected parent", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(parentName ?: "Not paired", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                signedInEmail?.let { "Connected to $it" }
                    ?: "Not connected — pair with the parent email and a code so live sync can start.",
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
                "🔒 Controlled by your parent — changing one needs the parent PIN. " +
                    "Anything left OFF asks you first in Approvals on Home " +
                    "(in-app only, no notifications).",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            SettingToggleRow(
                title = "Pause all remote features",
                subtitle = "While ON, parent remote requests are blocked on this phone",
                checked = remotePaused,
                onCheckedChange = { value -> lockedToggle { viewModel.setRemotePaused(value) } }
            )
            SettingToggleRow(
                title = "Auto-approve screenshots",
                subtitle = "Skip the approval dialog (Android still asks)",
                checked = autoScreenshot,
                onCheckedChange = { value -> lockedToggle { viewModel.setAutoScreenshot(value) } }
            )
            SettingToggleRow(
                title = "Auto-approve photo/video requests",
                subtitle = "Visible camera, 3s countdown; cancel anytime",
                checked = autoPhotoVideo,
                onCheckedChange = { value -> lockedToggle { viewModel.setAutoPhotoVideo(value) } }
            )
            SettingToggleRow(
                title = "Gallery sharing",
subtitle = "Parent can sync/download gallery files (needs media permission)",
                checked = gallerySharing,
                onCheckedChange = { value -> lockedToggle { viewModel.setGallerySharing(value) } }
            )
            SettingToggleRow(
                title = "Flashlight control",
                subtitle = "Parent can use the flashlight without asking",
                checked = flashlightControl,
                onCheckedChange = { value -> lockedToggle { viewModel.setFlashlightControl(value) } }
            )
            SettingToggleRow(
                title = "Open-app control",
                subtitle = "Parent can open apps without asking",
                checked = openAppControl,
                onCheckedChange = { value -> lockedToggle { viewModel.setOpenAppControl(value) } }
            )
            SettingToggleRow(
                title = "Screen-share auto-accept",
                subtitle = "Skip the approval dialog (Android still asks)",
                checked = screenShareAuto,
                onCheckedChange = { value -> lockedToggle { viewModel.setScreenShareAuto(value) } }
            )
            SettingToggleRow(
                title = "Call auto-answer",
                subtitle = "Answer parent calls automatically (mic permission needed)",
                checked = callAutoAnswer,
                onCheckedChange = { value -> lockedToggle { viewModel.setCallAutoAnswer(value) } }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Android still asks its own permission for screenshot/screen sharing.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        SectionCard {
            Text("Background connection", fontWeight = FontWeight.SemiBold)
            SettingToggleRow(
                title = "Background connection",
                subtitle = if (backgroundConnection) {
                    "ON — requests arrive instantly, screen off too. " +
                        "A minimal silent notification stays visible."
                } else {
                    "OFF — requests arrive when Guardian is open " +
                        "(plus a check about every 15 minutes)."
                },
                checked = backgroundConnection,
                onCheckedChange = { value -> lockedToggle { viewModel.setBackgroundConnection(value) } }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "For screen-off calls, also allow ignoring battery optimizations " +
                    "and full-screen notifications below.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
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
                subtitle = if (locationSharing) "ON — your parent can see shared locations" else "OFF — nothing is shared",
                checked = locationSharing,
                onCheckedChange = { value -> lockedToggle { viewModel.setLocationSharing(value) } }
            )
            SettingToggleRow(
                title = tr(language, "settings_location_history", "Location history"),
subtitle = "Save a location point about every 15 minutes (needs location sharing)",
                checked = locationHistoryEnabled,
                onCheckedChange = { value -> lockedToggle { viewModel.setLocationHistoryEnabled(value) } }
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
            Text("Website filter", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Blocks sites your parent listed (visible DNS filter/VPN). " +
                    "Turning it off needs the parent PIN.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            SettingToggleRow(
                title = "Website filter",
                subtitle = when {
                    filterRunning && ruleConfig.internetPaused ->
                        "ON — internet paused by parent"
                    filterRunning -> "ON — filtering is active"
                    filterVpnEnabled -> "ON — needs VPN permission to start"
                    else -> "OFF — no websites are filtered"
                },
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
            if (ruleConfig.filterCategories.isNotEmpty() || ruleConfig.blockedDomains.isNotEmpty()) {
                Text(
                    "Parent settings: " +
                        (if (ruleConfig.filterCategories.isNotEmpty())
                            "categories ${ruleConfig.filterCategories.joinToString(", ")}" else "") +
                        (if (ruleConfig.blockedDomains.isNotEmpty())
                            " • ${ruleConfig.blockedDomains.size} blocked site(s)" else ""),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Limits: DNS only, small sample lists — private DNS can bypass it. " +
                    "Internet pause applies only while this is on.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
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
                subtitle = "Safety reminders and Guardian alerts",
                checked = notifications,
                onCheckedChange = { viewModel.setNotifications(it) }
            )
            SettingToggleRow(
                title = tr(language, "settings_sound", "Notification sound"),
                subtitle = "Play a sound for Guardian alerts",
                checked = soundEnabled,
                onCheckedChange = { viewModel.setSoundEnabled(it) }
            )
            SettingToggleRow(
                title = tr(language, "settings_vibration", "Vibration"),
                subtitle = "Vibrate for Guardian alerts",
                checked = vibrationEnabled,
                onCheckedChange = { viewModel.setVibrationEnabled(it) }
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
        SectionCard {
            Text(tr(language, "settings_privacy", "Privacy"), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                tr(language, "child_visible_notice", "Guardian is visible — nothing is hidden.") +
                    " Your parent can only see what the toggles above allow: location " +
                    "(while sharing is on), app list and screen time, messages you send, " +
                    "and requests you approve. Bedtime/study lock and app-block are " +
                    "reminders inside Guardian — Guardian cannot block other apps. " +
                    "To unlink completely, use \"Disconnect parent\" at the top " +
                    "with the parent disconnect code: sharing turns off and this phone signs out.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        UninstallProtectionCard(viewModel)
        SecondaryButton(
            text = "Setup checklist",
            onClick = { navigate(ChildRoutes.CHECKLIST) },
            modifier = Modifier.fillMaxWidth()
        )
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
            "Guardian version 1.4.2 (Child mode) • ${viewModel.firebaseStatus}",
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
                "Pairing uses the parent email and a one-time code from the parent phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false; pendingLockedAction = null },
            title = { Text("Parent PIN needed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This setting is controlled by your parent. Enter the " +
                            "6-digit parent PIN (disconnect code) to change it on " +
                            "this phone. Your parent can also change it from their phone."
                    )
                    OutlinedTextField(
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
            onDismissRequest = { showDisconnect = false },
            title = { Text("Disconnect parent?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Location sharing will turn off, this device will sign out, " +
                            "and it will no longer be paired. Enter the parent " +
                            "disconnect code to continue — without it, this phone " +
                            "stays connected. You can pair again later with a new code."
                    )
                    OutlinedTextField(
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
        onDismissRequest = onDismiss,
        title = { Text("Switch mode?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isPaired) {
                    Text(
                        "This phone is connected to a parent. Enter the parent " +
                            "disconnect code to switch mode. Your parent generates " +
                            "it in Guardian Parent > Pair device. You can also " +
                            "disconnect first, then switch freely."
                    )
                    OutlinedTextField(
                        value = switchPin,
                        onValueChange = { switchPin = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Parent disconnect code") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        "This phone is not connected to a parent, so you can " +
                            "switch freely. You will go back to the mode chooser " +
                            "to pick Parent or Child mode."
                    )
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
