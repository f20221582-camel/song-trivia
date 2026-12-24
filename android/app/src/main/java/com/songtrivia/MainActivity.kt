package com.songtrivia

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.songtrivia.detect.ListenerStatus
import com.songtrivia.detect.TriviaListenerService
import com.songtrivia.history.HistoryScreen
import com.songtrivia.nowplaying.NowPlayingScreen
import com.songtrivia.setup.PermissionState
import com.songtrivia.setup.SetupScreen
import com.songtrivia.setup.SetupState
import com.songtrivia.setup.shouldOpenNotificationSettings
import com.songtrivia.songpage.SongPage
import com.songtrivia.songpage.songPageModel
import com.songtrivia.ui.theme.SongTriviaTheme
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {
    private var setupState by mutableStateOf(SetupState(false, false, false))

    /** A song page asked for by the notification, waiting to be shown. */
    private var requestedScreen by mutableStateOf<Screen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) requestedScreen = screenForIntent(intent.getStringExtra(EXTRA_SONG_KEY))
        enableEdgeToEdge()
        setContent {
            SongTriviaTheme {
                var continued by remember { mutableStateOf(prefs.getBoolean(KEY_CONTINUED, false)) }
                var forceSetup by rememberSaveable { mutableStateOf(false) }
                var route by rememberSaveable { mutableStateOf(Screen.NowPlaying.toRoute()) }
                var backRoute by rememberSaveable { mutableStateOf(Screen.NowPlaying.toRoute()) }
                val screen = screenFromRoute(route)
                val track by ListenerStatus.nowPlaying.collectAsState()
                val connected by ListenerStatus.connected.collectAsState()
                val paused by graph.settings.paused.collectAsState()
                val cached by remember(track?.key) {
                    track?.let { graph.store.song(it.key) } ?: flowOf(null)
                }.collectAsState(initial = null)
                val askNotifications = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    refreshSetupState()
                    val rationale = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                    if (shouldOpenNotificationSettings(granted, rationale)) {
                        startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                        )
                    }
                }

                fun openSong(key: String) {
                    if (screen !is Screen.Song) backRoute = route
                    route = Screen.Song(key).toRoute()
                }
                LaunchedEffect(requestedScreen) {
                    (requestedScreen as? Screen.Song)?.let { openSong(it.key) }
                    requestedScreen = null
                }
                BackHandler(enabled = screen is Screen.Song) { route = backRoute }

                val showSetup = setupState.shouldShowSetup(continued, forceSetup)
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        if (!showSetup) {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = screen == Screen.NowPlaying,
                                    onClick = { route = Screen.NowPlaying.toRoute() },
                                    icon = {},
                                    label = { Text("Now playing") },
                                )
                                NavigationBarItem(
                                    selected = screen == Screen.History,
                                    onClick = { route = Screen.History.toRoute() },
                                    icon = {},
                                    label = { Text("History") },
                                )
                            }
                        }
                    },
                ) { inner ->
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
                                    prefs.edit { putBoolean(KEY_CONTINUED, true) }
                                    forceSetup = false
                                },
                            )
                        } else {
                            when (screen) {
                                Screen.NowPlaying -> NowPlayingScreen(
                                    track = track,
                                    connected = connected,
                                    cached = cached,
                                    configured = graph.config.isConfigured,
                                    paused = paused,
                                    onPausedChange = graph.settings::setPaused,
                                    onOpenLink = ::openLink,
                                    onReconnect = {
                                        NotificationListenerService.requestRebind(
                                            ComponentName(this@MainActivity, TriviaListenerService::class.java),
                                        )
                                    },
                                    onOpenSetup = { forceSetup = true },
                                )
                                Screen.History -> {
                                    val rows by graph.store.history().collectAsState(initial = emptyList())
                                    HistoryScreen(rows, onOpen = ::openSong)
                                }
                                is Screen.Song -> SongScreen(screen.key)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SongScreen(key: String) {
        val song by remember(key) { graph.store.song(key) }.collectAsState(initial = null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
            val s = song
            if (s == null) {
                Text("No trivia saved for this song.", style = MaterialTheme.typography.bodyLarge)
            } else {
                SongPage(songPageModel(s), ::openLink)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedScreen = screenForIntent(intent.getStringExtra(EXTRA_SONG_KEY))
    }

    override fun onResume() {
        super.onResume()
        refreshSetupState()
    }

    private fun openLink(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            // No browser on the phone: nothing sensible to do.
        }
    }

    private val graph by lazy { (application as TriviaApp).graph }

    private fun refreshSetupState() {
        setupState = PermissionState.read(this)
    }

    private val prefs by lazy { getSharedPreferences("setup", MODE_PRIVATE) }

    companion object {
        /** Opens the song page for this song key (from the notification). */
        const val EXTRA_SONG_KEY = "com.songtrivia.extra.OPEN_SONG_KEY"
        private const val KEY_CONTINUED = "continued"
    }
}
