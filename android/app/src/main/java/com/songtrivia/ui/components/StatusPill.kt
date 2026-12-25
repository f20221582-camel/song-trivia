package com.songtrivia.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.songtrivia.ui.theme.Accent
import com.songtrivia.ui.theme.Raised
import com.songtrivia.ui.theme.TextSecondary

private val Problem = Color(0xFFF87171)

/** Whether song detection is running: a green or red dot and a word. */
@Composable
fun StatusPill(connected: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.background(Raised, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).background(if (connected) Accent else Problem, CircleShape))
        Text(
            if (connected) "Detection on" else "Not connected",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
        )
    }
}
