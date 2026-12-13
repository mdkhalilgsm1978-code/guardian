package com.guardian.parental.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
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
    const val ALERTS = "alerts"
    const val SETTINGS = "settings"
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
}

private val bottomRoutes = listOf(
    Routes.HOME, Routes.DEVICES, Routes.ACTIVITY, Routes.ALERTS, Routes.SETTINGS
)

@Composable
fun ParentApp(viewModel: ParentViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val unreadAlerts = alerts.count { !it.read }
    val sessionEmail by viewModel.sessionEmail.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            if (currentRoute in bottomRoutes) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.HOME,
                        onClick = { navController.navigateTopLevel(Routes.HOME) },
                        icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.DEVICES,
                        onClick = { navController.navigateTopLevel(Routes.DEVICES) },
                        icon = { Icon(Icons.Filled.Devices, contentDescription = "Devices") },
                        label = { Text("Devices") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.ACTIVITY,
                        onClick = { navController.navigateTopLevel(Routes.ACTIVITY) },
                        icon = { Icon(Icons.Filled.BarChart, contentDescription = "Activity") },
                        label = { Text("Activity") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.ALERTS,
                        onClick = { navController.navigateTopLevel(Routes.ALERTS) },
                        icon = {
                            BadgedBox(badge = {
                                if (unreadAlerts > 0) Badge { Text(unreadAlerts.toString()) }
                            }) {
                                Icon(Icons.Filled.Notifications, contentDescription = "Alerts")
                            }
                        },
                        label = { Text("Alerts") }
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.SETTINGS,
                        onClick = { navController.navigateTopLevel(Routes.SETTINGS) },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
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
                SplashScreen("Parental safety, with consent")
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
            composable(Routes.ACTIVITY) {
                ActivityScreen(viewModel = viewModel, navigate = { navController.navigate(it) })
            }
            composable(Routes.ALERTS) {
                AlertsScreen(viewModel = viewModel)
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
                DeviceOverviewScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.LOCATION) {
                LocationScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.SCREEN_TIME) {
                ScreenTimeScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.APPS) {
                AppsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.FILES) {
                FilesScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.GALLERY) {
                GalleryScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.SCREEN_SHARE) {
                ScreenShareScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.CALL) {
                CallScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.COMMANDS) {
                CommandsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
            composable(Routes.MESSAGES) {
                val messages by viewModel.messages.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { viewModel.markMessagesRead() }
                ScreenScaffold(title = "Messages", onBack = { navController.popBackStack() }) {
                    MessagesScreen(
                        messages = messages,
                        myRole = "PARENT",
                        onSend = { viewModel.sendMessage(it) },
                        cloudConfigured = viewModel.firebaseConfigured,
                        onSendVoice = { file, durationSec -> viewModel.sendVoice(file, durationSec) }
                    )
                }
            }
            composable(Routes.VAULT) {
                ScreenScaffold(title = "Vault", onBack = { navController.popBackStack() }) {
                    VaultScreen(repository = viewModel.repository)
                }
            }
            composable(Routes.CONNECTION) {
                val info by viewModel.deviceInfo.collectAsStateWithLifecycle()
                val cloudSync by viewModel.cloudSyncEnabled.collectAsStateWithLifecycle()
                val lastSync by viewModel.lastSyncMillis.collectAsStateWithLifecycle()
                val pending by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { viewModel.refreshDevice() }
                ScreenScaffold(title = "Connection", onBack = { navController.popBackStack() }) {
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
    androidx.compose.foundation.layout.Column {
        com.guardian.core.designsystem.GuardianTopBar(title = title, onBack = onBack)
        content()
    }
}
