package com.songtrivia

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.songtrivia.detect.ListenerStatus
import com.songtrivia.detect.TriviaListenerService
import com.songtrivia.nowplaying.NowPlayingScreen
import com.songtrivia.setup.PermissionState
import com.songtrivia.setup.SetupScreen
import com.songtrivia.setup.SetupState
import com.songtrivia.ui.theme.SongTriviaTheme

class MainActivity : ComponentActivity() {
    private var setupState by mutableStateOf(SetupState(false, false, false))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SongTriviaTheme {
                var continued by rememberSaveable { mutableStateOf(false) }
                var forceSetup by rememberSaveable { mutableStateOf(false) }
                val track by ListenerStatus.nowPlaying.collectAsState()
                val connected by ListenerStatus.connected.collectAsState()
                val askNotifications = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { refreshSetupState() }

                val showSetup = !setupState.canContinue || forceSetup || (!continued && !setupState.allDone)
                Scaffold(modifier = Modifier.fillMaxSize()) { inner ->
                    Box(Modifier.padding(inner)) {
                        if (showSetup) {
                            SetupScreen(
                                state = setupState,
                                onOpenNotificationAccess = {
                                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                },
                                onRequestPostNotifications = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onOpenBatterySettings = {
                                    startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                            .setData(Uri.fromParts("package", packageName, null)),
                                    )
                                },
                                onContinue = {
                                    continued = true
                                    forceSetup = false
                                },
                            )
                        } else {
                            NowPlayingScreen(
                                track = track,
                                connected = connected,
                                onReconnect = {
                                    NotificationListenerService.requestRebind(
                                        ComponentName(this@MainActivity, TriviaListenerService::class.java),
                                    )
                                },
                                onOpenSetup = { forceSetup = true },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSetupState()
    }

    private fun refreshSetupState() {
        setupState = PermissionState.read(this)
    }
}
