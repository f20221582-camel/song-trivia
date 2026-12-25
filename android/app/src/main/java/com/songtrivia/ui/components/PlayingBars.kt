package com.songtrivia.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.songtrivia.ui.theme.Accent

private val DURATIONS = listOf(500, 700, 600)
private val RESTING = listOf(0.45f, 0.8f, 0.6f)

/** Three little bars that bounce while music plays and rest when it doesn't. Give it a height. */
@Composable
fun PlayingBars(playing: Boolean, modifier: Modifier = Modifier, color: Color = Accent, barWidth: Dp = 3.dp) {
    val transition = rememberInfiniteTransition(label = "bars")
    val heights = DURATIONS.mapIndexed { i, ms ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(ms, easing = LinearEasing),
                RepeatMode.Reverse,
                initialStartOffset = StartOffset(i * 170),
            ),
            label = "bar$i",
        )
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(barWidth * 0.7f), verticalAlignment = Alignment.Bottom) {
        heights.forEachIndexed { i, h ->
            Box(
                Modifier
                    .width(barWidth)
                    .fillMaxHeight(if (playing) h.value else RESTING[i])
                    .background(color, RoundedCornerShape(1.dp)),
            )
        }
    }
}
