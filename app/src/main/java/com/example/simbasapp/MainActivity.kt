package com.example.simbasapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.simbasapp.ui.MainViewModel
import com.example.simbasapp.ui.ViewModelFactory
import com.example.simbasapp.ui.components.LoadingIndicator
import com.example.simbasapp.ui.navigation.SimbasNavGraph
import com.example.simbasapp.ui.theme.SimbasAppTheme
import com.example.simbasapp.worker.AttendanceReminderWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val factory = ViewModelFactory.getInstance(this)

        setContent {
            SimbasAppTheme {
                val context = LocalContext.current
                val mainViewModel: MainViewModel = viewModel(factory = factory)
                val userSession by mainViewModel.userSession.collectAsState()
                val appSettings by mainViewModel.appSettings.collectAsState()

                var notificationPermissionAsked by rememberSaveable { mutableStateOf(false) }
                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                LaunchedEffect(userSession?.isLogin, appSettings.reminderEnabled) {
                    val isLoggedIn = userSession?.isLogin == true
                    if (isLoggedIn && appSettings.reminderEnabled) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !notificationPermissionAsked &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionAsked = true
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        AttendanceReminderWorker.schedule(context)
                    } else if (userSession != null && (!isLoggedIn || !appSettings.reminderEnabled)) {
                        AttendanceReminderWorker.cancel(context)
                    }
                }

                when (val user = userSession) {
                    null -> LoadingIndicator()
                    else -> SimbasNavGraph(user = user, factory = factory)
                }
            }
        }
    }
}
