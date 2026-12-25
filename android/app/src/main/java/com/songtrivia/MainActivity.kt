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
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.songtrivia.detect.ListenerStatus
import com.songtrivia.detect.TriviaListenerService
import com.songtrivia.nowplaying.NowPlayingScreen
import com.songtrivia.nowplaying.nowPlayingContent
import com.songtrivia.setup.PermissionState
import com.songtrivia.setup.SetupScreen
import com.songtrivia.setup.SetupState
import com.songtrivia.setup.shouldOpenNotificationSettings
import com.songtrivia.songpage.SongPage
import com.songtrivia.songpage.songPageModel
import com.songtrivia.ui.components.CoverHeader
import com.songtrivia.ui.components.MessageCard
import com.songtrivia.ui.components.StatusBarScrim
import com.songtrivia.ui.components.rememberCoverLook
import com.songtrivia.ui.theme.SongTriviaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {
    private var setupState by mutableStateOf(SetupState(false, false, false))

    /** A song page asked for by the notification, waiting to be shown. */
    private var requestedScreen by mutableStateOf<Screen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) requestedScreen = screenForIntent(intent.getStringExtra(EXTRA_SONG_KEY))
        // Always dark, so light status and navigation icons whatever the phone's own theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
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
                val art by ListenerStatus.art.collectAsState()
                val unreachableKey by ListenerStatus.unreachableKey.collectAsState()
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
                // Screens draw under the status bar themselves (the cover's colour runs up behind it).
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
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
                                    art = art,
                                    connected = connected,
                                    content = nowPlayingContent(track, cached, graph.config.isConfigured, paused, unreachableKey),
                                    paused = paused,
                                    onPausedChange = graph.pause::setPaused,
                                    onOpenLink = ::openLink,
                                    onReconnect = {
                                        NotificationListenerService.requestRebind(
                                            ComponentName(this@MainActivity, TriviaListenerService::class.java),
                                        )
                                    },
                                    onOpenSetup = { forceSetup = true },
                                )
                                is Screen.Song -> SongScreen(screen.key, onBack = { route = backRoute })
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SongScreen(key: String, onBack: () -> Unit) {
        val song by remember(key) { graph.store.song(key) }.collectAsState(initial = null)
        val cover by produceState<Bitmap?>(null, key) {
            value = withContext(Dispatchers.IO) { graph.covers.cover(key) }
        }
        val look = rememberCoverLook(cover, key)
        val model = song?.let(::songPageModel)
        val scroll = rememberScrollState()
        Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            CoverHeader(
                look = look,
                key = key,
                title = model?.heading.orEmpty(),
                subtitle = model?.subtitle.orEmpty(),
                playing = false,
                onBack = onBack,
                onSettings = null,
            )
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (model == null) MessageCard("No trivia saved for this song.") else SongPage(model, look.colour, ::openLink)
                Spacer(Modifier.height(24.dp))
            }
        }
        StatusBarScrim(scroll)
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
