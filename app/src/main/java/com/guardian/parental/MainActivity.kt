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
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.data.GuardianPreferences
import com.guardian.core.designsystem.GuardianLogo
import com.guardian.core.designsystem.GuardianTheme
import com.guardian.core.designsystem.PremiumButton
import com.guardian.core.designsystem.SecondaryButton
import com.guardian.core.designsystem.SectionCard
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
 * One Safenest app, two modes. First launch asks "I am a Parent" or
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
                        "LOADING" -> SplashScreen("Safenest")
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
    // No dedicated artboard: Login.dc_24 header (84dp teal tile with the
    // real logo) + Main.dc_29 card/button chrome and tokens.
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(84.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            GuardianLogo(sizeDp = 68)
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Safenest",
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Safer screens, together.\nChoose whose phone this is.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
        if (onBack != null && previousMode != null) {
            Spacer(Modifier.height(20.dp))
            SecondaryButton(
                text = "\u2190 Back to ${if (previousMode == "PARENT") "Parent" else "Child"} mode",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(28.dp))
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.SupervisorAccount,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "This is the parent's phone",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "See how your family is doing",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            PremiumButton(
                text = "I am a Parent",
                onClick = { onChoose("PARENT") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(16.dp))
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.ChildCare,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "This is the child's phone",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "This device, protected together",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            SecondaryButton(
                text = "I am a Child",
                onClick = { onChoose("CHILD") },
                modifier = Modifier.fillMaxWidth(),
                bold = true
            )
        }
    }
}
