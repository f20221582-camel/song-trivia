package com.songtrivia.nowplaying

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.songtrivia.data.CachedSong
import com.songtrivia.detect.TrackInfo
import com.songtrivia.songpage.SongPage
import com.songtrivia.songpage.songPageModel
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen(
    track: TrackInfo?,
    connected: Boolean,
    cached: CachedSong?,
    configured: Boolean,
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

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (track == null) {
            Text("Nothing playing", style = MaterialTheme.typography.headlineMedium)
        } else {
            Text(track.title, style = MaterialTheme.typography.headlineMedium)
            Text(listOfNotNull(track.artist, track.album).joinToString(" · "))
        }
        Text(
            if (connected) "Song detection: connected" else "Song detection: not connected",
            style = MaterialTheme.typography.bodySmall,
        )
        if (!connected) {
            OutlinedButton(onClick = { reconnectTaps++; onReconnect() }) { Text("Reconnect") }
            if (reconnectFailed) OutlinedButton(onClick = onOpenSetup) { Text("Open setup") }
        }
        when {
            cached != null -> SongPage(songPageModel(cached), onOpenLink, showHeading = false)
            track == null -> Unit
            paused -> Text("Song Trivia is paused.", style = MaterialTheme.typography.bodyMedium)
            !configured -> Text("Server not set up: see README", style = MaterialTheme.typography.bodyMedium)
            else -> Text("Looking up trivia…", style = MaterialTheme.typography.bodyMedium)
        }
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pause Song Trivia", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = paused, onCheckedChange = onPausedChange)
        }
        TextButton(onClick = onOpenSetup) { Text("Setup") }
    }
}
