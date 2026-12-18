package com.guardian.parental.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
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
    const val PRIVACY = "privacy"
    const val TERMS = "terms"
    const val INTERNET = "internet"
    const val REWARDS = "rewards"
    const val FILTER = "website_filter"
    const val CHILDREN = "children"
    const val EDIT_PROFILE = "edit_profile"
    const val APP_UPDATE = "app_update"
    const val BEDTIME = "bedtime"
}

private val bottomRoutes = listOf(
    Routes.HOME, Routes.DEVICES, Routes.FOLDER, Routes.ALERTS,
    Routes.NOTIFICATIONS, Routes.PROFILE
)

@Composable
fun ParentApp(viewModel: ParentViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val sessionEmail by viewModel.sessionEmail.collectAsStateWithLifecycle()
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val verificationEmail by viewModel.emailVerificationEmail.collectAsStateWithLifecycle()
    var wasVerificationGated by remember { mutableStateOf(false) }
    LaunchedEffect(verificationEmail, sessionEmail) {
        if (verificationEmail != null) {
            wasVerificationGated = true
        } else if (wasVerificationGated) {
            wasVerificationGated = false
            if (!sessionEmail.isNullOrBlank()) {
                navController.navigate(Routes.HOME) {
                    popUpTo(Routes.SPLASH) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }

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
                // Back from the mail app: re-check verification so a
                // just-verified parent is let in without tapping.
                Lifecycle.Event.ON_RESUME ->
                    viewModel.refreshEmailVerification()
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

    val sn = snPalette()

    Scaffold(
        containerColor = sn.bg,
        bottomBar = {
            if (currentRoute in bottomRoutes) {
                // Design bottom nav: white radius-28 bar, mint selected pill.
                Box(
                    Modifier.background(sn.bg)
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(sn.card)
                            .border(1.dp, sn.border, RoundedCornerShape(28.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SfNavItem(
                            label = tr(lang, "nav_home", "Home", "হোম"),
                            icon = Icons.Rounded.Home,
                            selected = currentRoute == Routes.HOME,
                            modifier = Modifier.weight(1f)
                        ) { navController.navigateTopLevel(Routes.HOME) }
                        SfNavItem(
                            label = tr(lang, "nav_devices", "Devices", "ডিভাইস"),
                            icon = Icons.Rounded.Smartphone,
                            selected = currentRoute == Routes.DEVICES,
                            modifier = Modifier.weight(1f)
                        ) { navController.navigateTopLevel(Routes.DEVICES) }
                        SfNavItem(
                            label = tr(lang, "nav_shared", "Shared", "শেয়ার্ড"),
                            icon = Icons.Rounded.Folder,
                            selected = currentRoute == Routes.FOLDER,
                            modifier = Modifier.weight(1f)
                        ) { navController.navigateTopLevel(Routes.FOLDER) }
                        SfNavItem(
                            label = tr(lang, "nav_alerts", "Alerts", "সতর্কতা"),
                            icon = Icons.Rounded.Notifications,
                            selected = currentRoute == Routes.ALERTS ||
                                currentRoute == Routes.NOTIFICATIONS,
                            modifier = Modifier.weight(1f)
                        ) { navController.navigateTopLevel(Routes.ALERTS) }
                        SfNavItem(
                            label = tr(lang, "nav_profile", "Profile", "প্রোফাইল"),
                            icon = Icons.Rounded.Person,
                            selected = currentRoute == Routes.PROFILE,
                            modifier = Modifier.weight(1f)
                        ) { navController.navigateTopLevel(Routes.PROFILE) }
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
                FolderScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
            }
            composable(Routes.REPORTS) {
                ReportsScreen(viewModel = viewModel, navigate = { navController.navigate(it) }, onBack = { navController.popBackStack() })
            }
            composable(Routes.ACTIVITY) {
                ActivityLogScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    navigate = { navController.navigate(it) }
                )
            }
            composable(Routes.CHILDREN) {
                ChildrenScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    navigate = { navController.navigate(it) }
                )
            }
            composable(Routes.EDIT_PROFILE) {
                EditProfileScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.APP_UPDATE) {
                AppUpdateScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.NOTIFICATIONS) {
                NotificationsCenterScreen(viewModel = viewModel, navigate = { navController.navigate(it) }, onBack = { navController.popBackStack() })
            }
            composable(Routes.ALERTS) {
                NotificationsCenterScreen(viewModel = viewModel, navigate = { navController.navigate(it) }, onBack = null)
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
                ScreenTimeScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    navigate = { navController.navigate(it) }
                )
            }
            composable(Routes.BEDTIME) {
                BedtimeScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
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
    if (currentDestination?.route == route) return
    navigate(route) {
        // Start destination is SPLASH, which is popped inclusively after
        // login, so popUpTo(start) can fail to find it and tabs (Profile
        // especially, as the last/restored one) may not open. Anchor on
        // HOME, which is always in the signed-in back stack.
        popUpTo(Routes.HOME) { saveState = true }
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
    val sn = snPalette()
    Column(Modifier.fillMaxSize().background(sn.bg)) {
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
            SnHeader(title = title, onBack = onBack)
        }
        Box(Modifier.weight(1f)) {
            content()
        }
    }
}

/** One design bottom-nav item: 22dp icon, 11sp label, mint selected pill. */
@Composable
private fun SfNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val sn = snPalette()
    val fg = if (selected) sn.deep else sn.muted
    Column(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) sn.mint else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(22.dp))
        Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
