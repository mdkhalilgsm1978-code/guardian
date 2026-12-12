package com.guardian.parental.child.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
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

@Composable
fun ChildApp(viewModel: ChildViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val pairedParent by viewModel.pairedParentName.collectAsStateWithLifecycle()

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
                        cloudConfigured = viewModel.firebaseConfigured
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
                IncomingCallScreen(onBack = { navController.popBackStack() })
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
    var code by remember { mutableStateOf("") }
    var parentName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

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
            text = "Approve pairing",
            onClick = {
                viewModel.approvePairing(code, parentName) { success, text ->
                    message = text
                    isError = !success
                    if (success) onPaired()
                }
            },
            modifier = Modifier.fillMaxWidth(),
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
fun ChildHomeScreen(viewModel: ChildViewModel, navigate: (String) -> Unit) {
    val context = LocalContext.current
    val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
    val parentName by viewModel.pairedParentName.collectAsStateWithLifecycle()
    val locationSharing by viewModel.locationSharingEnabled.collectAsStateWithLifecycle()
    val latestLocation by viewModel.latestLocation.collectAsStateWithLifecycle()
    val todayMinutes by viewModel.todayUsageMinutes.collectAsStateWithLifecycle()
    val dailyLimit by viewModel.dailyLimitMinutes.collectAsStateWithLifecycle()
    val bedtime by viewModel.bedtime.collectAsStateWithLifecycle()
    val rules by viewModel.safetyRules.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isSharingScreen by ScreenShareService.isSharing.collectAsStateWithLifecycle()
    val frames by ScreenShareService.framesCaptured.collectAsStateWithLifecycle()

    var locationPermission by remember { mutableStateOf(viewModel.hasLocationPermission) }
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

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        locationPermission = result.values.any { it }
        if (locationPermission) viewModel.shareLocationNow()
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationPermission = granted }
    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenShareService.start(context, result.resultCode, result.data!!)
        }
    }

    LaunchedEffect(Unit) { viewModel.refresh() }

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
                    "Connected parent: ${parentName ?: "not paired"}",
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

        if (locationSharing || isSharingScreen) {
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
                        if (locationSharing) append("Location sharing is ON. ")
                        if (isSharingScreen) append("Screen sharing is ON ($frames frames). ")
                        append("You can stop sharing below at any time.")
                    },
                    color = GuardianColors.Warning,
                    fontWeight = FontWeight.SemiBold
                )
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
            Text("Screen sharing", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                if (isSharingScreen) {
                    "Sharing is ON. A notification with a Stop button is always visible."
                } else {
                    "Off. Sharing only starts when you tap below and accept Android's permission dialog."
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
                        val manager = context.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE)
                            as MediaProjectionManager
                        mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        SecondaryButton(
            text = "Preview incoming call screen",
            onClick = { navigate(ChildRoutes.CALL) },
            modifier = Modifier.fillMaxWidth()
        )
        SecondaryButton(
            text = "Call parent",
            onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
                } catch (e: Exception) {
                    // No dialer available.
                }
            },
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

enum class IncomingCallState { RINGING, CONNECTED, ENDED }

@Composable
fun IncomingCallScreen(onBack: () -> Unit) {
    var state by remember { mutableStateOf(IncomingCallState.RINGING) }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        if (state == IncomingCallState.CONNECTED) {
            while (true) {
                delay(1000)
                seconds += 1
            }
        }
    }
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
                when (state) {
                    IncomingCallState.RINGING -> "Parent is calling…"
                    IncomingCallState.CONNECTED -> "Connected • ${seconds / 60}:${String.format("%02d", seconds % 60)}"
                    IncomingCallState.ENDED -> "Call ended"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Microphone and camera only turn on if you accept. Nothing is recorded secretly.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            when (state) {
                IncomingCallState.RINGING -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PremiumButton(
                        text = "Accept",
                        onClick = { state = IncomingCallState.CONNECTED },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Call
                    )
                    SecondaryButton(
                        text = "Reject",
                        onClick = { state = IncomingCallState.ENDED },
                        modifier = Modifier.weight(1f)
                    )
                }
                IncomingCallState.CONNECTED -> PremiumButton(
                    text = "End call",
                    onClick = { state = IncomingCallState.ENDED },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.CallEnd
                )
                IncomingCallState.ENDED -> SecondaryButton(
                    text = "Back",
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth()
                )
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
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val biometric by viewModel.biometricEnabled.collectAsStateWithLifecycle()
    val notifications by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val locationSharing by viewModel.locationSharingEnabled.collectAsStateWithLifecycle()
    val isSharingScreen by ScreenShareService.isSharing.collectAsStateWithLifecycle()
    var showDisconnect by remember { mutableStateOf(false) }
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
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = "Disconnect parent",
                onClick = { showDisconnect = true },
                modifier = Modifier.fillMaxWidth()
            )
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
        Text(
            "Guardian Child version 1.0.0 • ${viewModel.firebaseStatus}",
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

    if (showDisconnect) {
        ConfirmationDialog(
            title = "Disconnect parent?",
            message = "Location sharing will turn off and this device will no longer be paired. You can pair again later with a new code.",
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
