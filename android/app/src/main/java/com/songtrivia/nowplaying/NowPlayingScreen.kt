package com.songtrivia.nowplaying

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.songtrivia.detect.TrackInfo
import kotlinx.coroutines.delay

@Composable
fun NowPlayingScreen(
    track: TrackInfo?,
    connected: Boolean,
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
        modifier = Modifier.fillMaxSize().padding(24.dp),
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
    }
}
