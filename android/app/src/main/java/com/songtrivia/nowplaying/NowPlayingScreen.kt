package com.songtrivia.nowplaying

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.songtrivia.detect.TrackInfo
import com.songtrivia.songpage.SongPage
import com.songtrivia.ui.components.CoverHeader
import com.songtrivia.ui.components.MessageCard
import com.songtrivia.ui.components.PlayingBars
import com.songtrivia.ui.components.ShimmerCard
import com.songtrivia.ui.components.StatusBarScrim
import com.songtrivia.ui.components.StatusPill
import com.songtrivia.ui.components.rememberCoverLook
import com.songtrivia.ui.theme.Accent
import com.songtrivia.ui.theme.Background
import com.songtrivia.ui.theme.Card
import com.songtrivia.ui.theme.OnAccent
import com.songtrivia.ui.theme.Raised
import com.songtrivia.ui.theme.TextHint
import com.songtrivia.ui.theme.TextPrimary
import com.songtrivia.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen(
    track: TrackInfo?,
    art: Bitmap?,
    connected: Boolean,
    content: NowPlayingContent,
    paused: Boolean,
    onPausedChange: (Boolean) -> Unit,
    onOpenLink: (String) -> Unit,
    onReconnect: () -> Unit,
    onOpenSetup: () -> Unit,
) {
    var reconnectTaps by remember { mutableIntStateOf(0) }
    var reconnectFailed by remember { mutableStateOf(false) }
    LaunchedEffect(reconnectTaps, connected) {
        reconnectFailed = false
        if (reconnectTaps > 0 && !connected) {
            delay(3_000)
            reconnectFailed = true
        }
    }
    val look = rememberCoverLook(art, track?.key ?: "")

    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        AnimatedContent(
            targetState = track,
            contentKey = { it?.key },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "header",
        ) { shown ->
            if (shown == null) {
                EmptyHeader(onOpenSetup)
            } else {
                CoverHeader(
                    look = look,
                    key = shown.key,
                    title = shown.title,
                    subtitle = listOfNotNull(shown.artist, shown.album).joinToString(" · "),
                    playing = true,
                    onBack = null,
                    onSettings = onOpenSetup,
                )
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(connected)
                if (!connected) {
                    OutlinedButton(onClick = { reconnectTaps++; onReconnect() }, shape = CircleShape) {
                        Text("Reconnect", color = TextPrimary)
                    }
                    if (reconnectFailed) {
                        OutlinedButton(onClick = onOpenSetup, shape = CircleShape) { Text("Open setup", color = TextPrimary) }
                    }
                }
            }
            Crossfade(targetState = content, label = "content") { c ->
                when (c) {
                    is NowPlayingContent.Page -> SongPage(c.model, look.colour, onOpenLink)
                    NowPlayingContent.Looking -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ShimmerCard()
                        ShimmerCard()
                    }
                    NowPlayingContent.Paused -> MessageCard("Song Trivia is paused.")
                    NowPlayingContent.Unreachable -> MessageCard("Couldn't reach the trivia server. It will try again next time this song plays.")
                    NowPlayingContent.NotConfigured -> MessageCard("Server not set up: see README")
                    NowPlayingContent.Nothing -> Unit
                }
            }
            PauseCard(paused, onPausedChange)
            Spacer(Modifier.height(24.dp))
        }
    }
    StatusBarScrim(scroll)
    }
}

/** Nothing playing: resting bars and a nudge to play something. */
@Composable
private fun EmptyHeader(onOpenSetup: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Raised, Background)))
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp)) {
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenSetup) {
                Icon(Icons.Outlined.Settings, contentDescription = "Setup", tint = TextPrimary)
            }
        }
        Spacer(Modifier.height(72.dp))
        Surface(Modifier.size(120.dp), shape = RoundedCornerShape(12.dp), color = Card) {
            PlayingBars(playing = false, modifier = Modifier.padding(36.dp), color = TextHint, barWidth = 8.dp)
        }
        Spacer(Modifier.height(24.dp))
        Text("Play a song in any app", style = MaterialTheme.typography.headlineMedium, color = TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Trivia about it shows up here and in your notifications.",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun PauseCard(paused: Boolean, onPausedChange: (Boolean) -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Card) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Pause Song Trivia", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text("No new cards until you turn it back on.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Switch(
                checked = paused,
                onCheckedChange = onPausedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = OnAccent,
                    checkedTrackColor = Accent,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = Raised,
                    uncheckedBorderColor = TextHint,
                ),
            )
        }
    }
}
