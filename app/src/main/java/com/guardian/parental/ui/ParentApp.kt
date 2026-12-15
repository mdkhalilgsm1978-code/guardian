package com.guardian.parental.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.guardian.core.designsystem.GuardianTopBar
import com.guardian.core.ui.ConnectionScreen
import com.guardian.core.ui.LegalScreen
import com.guardian.core.ui.MessagesScreen
import com.guardian.core.ui.PRIVACY_POLICY_TEXT
import com.guardian.core.ui.SplashScreen
import com.guardian.core.ui.TERMS_TEXT
import com.guardian.core.ui.VaultScreen
import com.guardian.parental.viewmodel.ParentViewModel
import kotlinx.coroutines.delay

object Routes {
    const val SPLASH = "splash"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT = "forgot"
    const val HOME = "home"
    const val DEVICES = "devices"
    const val ACTIVITY = "activity"
    const val REPORTS = "reports"
    const val FOLDER = "folder"
    const val ALERTS = "alerts"
    const val NOTIFICATIONS = "notifications"
    const val SETTINGS = "settings"
    const val PROFILE = "profile"
    const val PAIR = "pair"
    const val DEVICE_OVERVIEW = "device_overview"
    const val LOCATION = "location"
    const val SCREEN_TIME = "screen_time"
    const val APPS = "apps"
    const val FILES = "files"
    const val GALLERY = "gallery"
    const val SCREEN_SHARE = "screen_share"
    const val CALL = "call"
    const val COMMANDS = "commands"
    const val MESSAGES = "messages"
    const val VAULT = "vault"
    const val CONNECTION = "connection"
    const val PRIVACY = "privacy"
    const val TERMS = "terms"
    const val INTERNET = "internet"
    const val REWARDS = "rewards"
    const val FILTER = "website_filter"
}

private val bottomRoutes = listOf(
    Routes.HOME, Routes.DEVICES, Routes.FOLDER, Routes.NOTIFICATIONS, Routes.PROFILE
)

@Composable
fun ParentApp(viewModel: ParentViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val unreadAlerts = alerts.count { !it.read }
    val sessionEmail by viewModel.sessionEmail.collectAsStateWithLifecycle()
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val verificationEmail by viewModel.emailVerificationEmail.collectAsStateWithLifecycle()

    // ---- App-lock PIN (parent mode only; child mode never locks) ----
    val lockPinSet by viewModel.parentLockPinSet.collectAsStateWithLifecycle()
    val sessionKnown by viewModel.sessionEmailKnown.collectAsStateWithLifecycle()
    val lockTimeout by viewModel.parentLockTimeoutMinutes.collectAsStateWithLifecycle()
    // null = not decided yet this process, true = locked, false = unlocked.
    var locked by remember { mutableStateOf<Boolean?>(null) }
    var backgroundedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(lockPinSet, sessionKnown) {
        if (locked == null && lockPinSet != null &&
            sessionKnown != "\u0000LOADING"
        ) {
            locked = lockPinSet == true && !sessionKnown.isNullOrBlank()
        }
        // Signed out while locked: the login screen is not PIN-gated.
        if (sessionKnown != "\u0000LOADING" && sessionKnown.isNullOrBlank() &&
            locked == true
        ) {
            locked = false
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, lockPinSet, lockTimeout, sessionEmail) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP ->
                    backgroundedAt = System.currentTimeMillis()
                Lifecycle.Event.ON_START -> {
                    val away = System.currentTimeMillis() - backgroundedAt
                    if (backgroundedAt > 0L && lockPinSet == true &&
                        !sessionEmail.isNullOrBlank() && lockTimeout >= 0 &&
                        away >= lockTimeout.toLong() * 60_000L
                    ) {
                        locked = true
                    }
                    backgroundedAt = 0L
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = GuardianBlue,
        selectedTextColor = GuardianBlue,
        indicatorColor = GuardianBlue.copy(alpha = 0.16f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Scaffold(
        bottomBar = {
            if (currentRoute in bottomRoutes) {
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
                            selected = currentRoute == Routes.HOME,
                            onClick = { navController.navigateTopLevel(Routes.HOME) },
                            icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                            label = { Text(tr(lang, "nav_home", "Home", "হোম")) },
                            colors = itemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.DEVICES,
                            onClick = { navController.navigateTopLevel(Routes.DEVICES) },
                            icon = { Icon(Icons.Rounded.Devices, contentDescription = "Devices") },
                            label = { Text(tr(lang, "nav_devices", "Devices", "ডিভাইস")) },
                            colors = itemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.FOLDER,
                            onClick = { navController.navigateTopLevel(Routes.FOLDER) },
                            icon = { Icon(Icons.Rounded.Folder, contentDescription = "Folder") },
                            label = { Text(tr(lang, "nav_folder", "Folder", "ফোল্ডার")) },
                            colors = itemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.NOTIFICATIONS,
                            onClick = { navController.navigateTopLevel(Routes.NOTIFICATIONS) },
                            icon = {
                                BadgedBox(badge = {
                                    if (unreadAlerts > 0) {
                                        Badge(containerColor = GuardianBlue, contentColor = Color.White) {
                                            Text(unreadAlerts.toString())
                                        }
                                    }
                                }) {
                                    Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                                }
                            },
                            label = { Text(tr(lang, "nav_notifications", "Notifications", "নোটিফিকেশন")) },
                            colors = itemColors
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.PROFILE,
                            onClick = { navController.navigateTopLevel(Routes.PROFILE) },
                            icon = { Icon(Icons.Rounded.Person, contentDescription = "Profile") },
                            label = { Text(tr(lang, "nav_profile", "Profile", "প্রোফাইল")) },
                            colors = itemColors
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.SPLASH,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.SPLASH) {
                SplashScreen("Parent")
                LaunchedEffect(sessionEmail) {
                    delay(1400)
                    val destination = if (sessionEmail.isNullOrBlank()) Routes.LOGIN else Routes.HOME
                    navController.navigate(destination) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            composable(Routes.LOGIN) {
                LoginScreen(
                    viewModel = viewModel,
                    onLoggedIn = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onRegister = { navController.navigate(Routes.REGISTER) },
                    onForgot = { navController.navigate(Routes.FORGOT) }
                )
            }
            composable(Routes.REGISTER) {
                RegisterScreen(
                    viewModel = viewModel,
                    onRegistered = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Routes.FORGOT) {
                ForgotPasswordScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.HOME) {
                DashboardScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
            }
            composable(Routes.DEVICES) {
                DevicesScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
            }
            composable(Routes.FOLDER) {
                FolderScreen(viewModel = viewModel)
            }
            composable(Routes.REPORTS) {
                ReportsScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
            }
            composable(Routes.ACTIVITY) {
                ReportsScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
            }
            composable(Routes.NOTIFICATIONS) {
                NotificationsCenterScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
            }
            composable(Routes.ALERTS) {
                NotificationsCenterScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
            }
            composable(Routes.PROFILE) {
                SettingsScreen(
                    viewModel = viewModel,
                    navigate = { navController.navigate(it) },
                    onLoggedOut = {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(Routes.HOME) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    viewModel = viewModel,
                    navigate = { navController.navigate(it) },
                    onLoggedOut = {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(Routes.HOME) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(Routes.PAIR) {
                PairDeviceScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.DEVICE_OVERVIEW) {
                DeviceOverviewScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    navigate = { navController.navigate(it) }
                )
            }
            composable(Routes.LOCATION) {
                LocationSafetyScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.SCREEN_TIME) {
                ScreenTimeScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.APPS) {
                AppsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    navigate = { navController.navigate(it) }
                )
            }
            composable(Routes.INTERNET) {
                InternetControlScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    navigate = { navController.navigate(it) }
                )
            }
            composable(Routes.REWARDS) {
                RewardsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.FILTER) {
                WebsiteFilterScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.FILES) {
                FilesScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.GALLERY) {
                GalleryScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.SCREEN_SHARE) {
                ScreenShareScreen(viewModel = viewModel, onBack = { navController.popBackStack() }, onOpenFolder = { navController.navigate(Routes.FOLDER) })
            }
            composable(Routes.CALL) {
                CallScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.COMMANDS) {
                CommandsScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onOpenFolder = { navController.navigate(Routes.FOLDER) }
                )
            }
            composable(Routes.MESSAGES) {
                val messages by viewModel.messages.collectAsStateWithLifecycle()
                val childOnline by viewModel.childOnline.collectAsStateWithLifecycle()
                val connected by viewModel.hasConnectedDevice.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { viewModel.markMessagesRead() }
                ScreenScaffold(title = "Messages", onBack = { navController.popBackStack() }) {
                    MessagesScreen(
                        messages = messages,
                        myRole = "PARENT",
                        onSend = { viewModel.sendMessage(it) },
                        cloudConfigured = true,
                        onSendVoice = { file, durationSec -> viewModel.sendVoice(file, durationSec) },
                        sendEnabled = childOnline,
                        disabledLabel = if (connected) "Device offline" else "No device connected"
                    )
                }
            }
            composable(Routes.VAULT) {
                ScreenScaffold(title = "Vault", onBack = { navController.popBackStack() }) {
                    VaultScreen(repository = viewModel.repository)
                }
            }
            composable(Routes.CONNECTION) {
                val devices by viewModel.devices.collectAsStateWithLifecycle()
                val activeId by viewModel.activeDeviceId.collectAsStateWithLifecycle()
                val childOnline by viewModel.childOnline.collectAsStateWithLifecycle()
                val cloudSync by viewModel.cloudSyncEnabled.collectAsStateWithLifecycle()
                val lastSync by viewModel.lastSyncMillis.collectAsStateWithLifecycle()
                val pending by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
                val child = devices.filter { it.paired && !it.revoked }
                    .firstOrNull { it.deviceId == activeId }
                    ?: devices.firstOrNull { it.paired && !it.revoked }
                ScreenScaffold(title = "Connection", onBack = { navController.popBackStack() }) {
                    ConnectionScreen(
                        isOnline = childOnline,
                        networkType = child?.networkType ?: "",
                        cloudConfigured = child != null,
                        cloudSyncEnabled = cloudSync,
                        lastSyncMillis = lastSync,
                        pendingCount = pending,
                        onToggleCloudSync = { viewModel.setCloudSync(it) },
                        onSyncNow = { viewModel.syncNow() }
                    )
                }
            }
            composable(Routes.PRIVACY) {
                ScreenScaffold(title = "Privacy policy", onBack = { navController.popBackStack() }) {
                    LegalScreen("Privacy policy", PRIVACY_POLICY_TEXT)
                }
            }
            composable(Routes.TERMS) {
                ScreenScaffold(title = "Terms of service", onBack = { navController.popBackStack() }) {
                    LegalScreen("Terms of service", TERMS_TEXT)
                }
            }
        }
    }

    // Blocking email-verification gate: covers splash/login/home until
    // the parent verifies their email or signs out.
    val gateEmail = verificationEmail
    if (gateEmail != null) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            EmailVerificationScreen(
                viewModel = viewModel,
                email = gateEmail,
                onVerified = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onSignOut = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }
    }

    // App-lock gate: covers everything (including bottom bar) until
    // the parent unlocks with PIN/biometrics or resets via password.
    if (locked == true) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            ParentLockScreen(
                viewModel = viewModel,
                onUnlocked = { locked = false }
            )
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
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column {
        GuardianTopBar(title = title, onBack = onBack)
        content()
    }
}
