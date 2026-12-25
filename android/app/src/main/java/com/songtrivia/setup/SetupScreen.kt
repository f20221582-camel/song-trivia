package com.songtrivia.setup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.songtrivia.ui.components.PlayingBars
import com.songtrivia.ui.theme.Accent
import com.songtrivia.ui.theme.Card
import com.songtrivia.ui.theme.OnAccent
import com.songtrivia.ui.theme.Raised
import com.songtrivia.ui.theme.TextHint
import com.songtrivia.ui.theme.TextPrimary
import com.songtrivia.ui.theme.TextSecondary

@Composable
fun SetupScreen(
    state: SetupState,
    onOpenNotificationAccess: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onContinue: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlayingBars(playing = true, modifier = Modifier.height(28.dp), barWidth = 5.dp)
            Spacer(Modifier.size(14.dp))
            Text("Song Trivia", style = MaterialTheme.typography.displaySmall, color = TextPrimary)
        }
        Text(
            "A fact about the song you're playing, in any music app. It needs three things:",
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
        )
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
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = onContinue,
            enabled = state.canContinue,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Accent,
                contentColor = OnAccent,
                disabledContainerColor = Raised,
                disabledContentColor = TextHint,
            ),
        ) { Text("Continue", style = MaterialTheme.typography.labelLarge) }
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
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Card) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(28.dp).background(if (done) Accent else Raised, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) {
                        Icon(Icons.Filled.Check, contentDescription = "Done", tint = OnAccent, modifier = Modifier.size(18.dp))
                    } else {
                        Text("$number", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
                Spacer(Modifier.size(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
            }
            if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            if (!done) {
                OutlinedButton(onClick = onClick, shape = CircleShape, border = BorderStroke(1.dp, TextHint)) {
                    Text(buttonLabel, color = TextPrimary)
                }
            }
        }
    }
}
