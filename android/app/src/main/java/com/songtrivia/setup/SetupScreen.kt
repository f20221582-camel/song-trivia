package com.songtrivia.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SetupScreen(
    state: SetupState,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onContinue: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("Song Trivia", style = MaterialTheme.typography.headlineMedium)
        Text("Song Trivia shows a fact about the song you're playing, in any music app. It needs three things:")
        SetupStep(
            number = 1,
            title = "Let Song Trivia see what's playing",
            note = "The app never reads your notifications' contents.",
            done = state.hasNotificationAccess,
            buttonLabel = "Open notification access",
            onClick = onOpenNotificationAccess,
        )
        SetupStep(
            number = 2,
            title = "Allow Song Trivia's notifications",
            note = null,
            done = state.canPostNotifications,
            buttonLabel = "Allow",
            onClick = onRequestPostNotifications,
        )
        SetupStep(
            number = 3,
            title = "Keep it running on Samsung",
            note = "Set Battery to Unrestricted. Then check Settings › Battery › Background usage limits: " +
                "Song Trivia must not be in Sleeping apps or Deep sleeping apps.",
            done = state.isBatteryUnrestricted,
            buttonLabel = "Open battery settings",
            onClick = onOpenBatterySettings,
        )
        Button(onClick = onContinue, enabled = state.canContinue) { Text("Continue") }
    }
}

@Composable
private fun SetupStep(
    number: Int,
    title: String,
    note: String?,
    done: Boolean,
    buttonLabel: String,
    onClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (done) "✓  $number. $title" else "$number. $title", style = MaterialTheme.typography.titleMedium)
        }
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall)
        if (!done) OutlinedButton(onClick = onClick) { Text(buttonLabel) }
    }
}
