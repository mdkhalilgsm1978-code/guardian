package com.guardian.parental

import android.app.Application
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.GuardianPreferences
import com.guardian.core.designsystem.GuardianColors
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.GuardianTheme
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
import com.guardian.core.designsystem.StatusPill
import com.guardian.core.notifications.NotificationHelper
import com.guardian.core.sync.SyncScheduler
import com.guardian.core.ui.SplashScreen
import com.guardian.parental.child.ui.ChildApp
import com.guardian.parental.child.viewmodel.ChildViewModel
import com.guardian.parental.ui.ParentApp
import com.guardian.parental.viewmodel.ParentViewModel
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class GuardianApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        SyncScheduler.schedulePeriodic(this)
    }
}

/**
 * One Guardian app, two modes. First launch asks "I am a Parent" or
 * "I am a Child" and stores the choice; Settings in both modes has
 * "Switch mode" which clears the choice and returns to this chooser.
 * Install the same APK on both phones and pick the right mode on each.
 */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var preferences: GuardianPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Wake/show for incoming-call full-screen notifications.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        setContent {
            val appMode by preferences.appMode.collectAsState(initial = "LOADING")
            val themeMode by preferences.themeMode.collectAsStateWithLifecycle(initialValue = "system")
            val darkTheme = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            GuardianTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (appMode) {
                        "LOADING" -> SplashScreen("Parental safety, with consent")
                        "PARENT" -> {
                            val viewModel: ParentViewModel = hiltViewModel()
                            ParentApp(viewModel)
                        }
                        "CHILD" -> {
                            val viewModel: ChildViewModel = hiltViewModel()
                            ChildApp(viewModel)
                        }
                        else -> {
                            val previousMode by preferences.previousAppMode
                                .collectAsState(initial = null)
                            ModeChooserScreen(
                                previousMode = previousMode,
                                onBack = previousMode?.let { prev ->
                                    {
                                        kotlinx.coroutines.MainScope().launch {
                                            preferences.setAppMode(prev)
                                        }
                                    }
                                },
                                onChoose = { mode ->
                                // Stored in DataStore; UI switches automatically.
                                    kotlinx.coroutines.MainScope().launch {
                                        preferences.setAppMode(mode)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModeChooserScreen(
    onChoose: (String) -> Unit,
    previousMode: String? = null,
    onBack: (() -> Unit)? = null
) {
    // System back returns to the previous mode instead of trapping here.
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Navy gradient hero
        Box(
            Modifier.fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(GuardianColors.DarkCardElevated, GuardianColors.DarkNavy)
                    ),
                    RoundedCornerShape(24.dp)
                )
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GuardianLogo(sizeDp = 96)
                Spacer(Modifier.height(16.dp))
                Text(
                    "GUARDIAN",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Install Guardian on both phones, then choose the mode " +
                        "for this phone. Nothing is hidden.",
                    color = GuardianColors.SecondaryText,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(14.dp))
                StatusPill(text = "Visible & consent-based", color = GuardianColors.SecondaryBlue, showDot = true)
            }
        }
        if (onBack != null && previousMode != null) {
            Spacer(Modifier.height(16.dp))
            SecondaryButton(
                text = "← Back to ${if (previousMode == "PARENT") "Parent" else "Child"} mode",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(20.dp))
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp)
                        .background(GuardianColors.Primary.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.SupervisorAccount,
                        contentDescription = null,
                        tint = GuardianColors.Primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "This is the parent's phone",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Location, screen time, messages, alerts and visible requests.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            PremiumButton(
                text = "I am a Parent",
                onClick = { onChoose("PARENT") },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.SupervisorAccount
            )
        }
        Spacer(Modifier.height(16.dp))
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp)
                        .background(GuardianColors.SecondaryBlue.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.ChildCare,
                        contentDescription = null,
                        tint = GuardianColors.SecondaryBlue,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "This is the child's phone",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Connect to your parent, approve requests, stop sharing anytime.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            SecondaryButton(
                text = "I am a Child",
                onClick = { onChoose("CHILD") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Child mode is clearly labelled Guardian — never disguised.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
