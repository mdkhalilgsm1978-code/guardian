package com.guardian.parental.child

import android.app.Application
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guardian.core.designsystem.GuardianTheme
import com.guardian.core.notifications.NotificationHelper
import com.guardian.core.sync.SyncScheduler
import com.guardian.parental.child.ui.ChildApp
import com.guardian.parental.child.viewmodel.ChildViewModel
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class GuardianChildApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        SyncScheduler.schedulePeriodic(this)
    }
}

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: ChildViewModel = hiltViewModel()
            val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
            GuardianTheme(darkTheme = darkMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ChildApp(viewModel)
                }
            }
        }
    }
}
