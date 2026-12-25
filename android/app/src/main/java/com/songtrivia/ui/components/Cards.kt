package com.songtrivia.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.songtrivia.data.Fact
import com.songtrivia.ui.theme.Card
import com.songtrivia.ui.theme.Raised
import com.songtrivia.ui.theme.TextPrimary
import com.songtrivia.ui.theme.TextSecondary

private val CardShape = RoundedCornerShape(12.dp)

/** The first fact, big, on the cover's colour (always dark enough for white text). */
@Composable
fun HeroCard(fact: Fact, colour: Color, onOpenLink: (String) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = CardShape, color = colour, contentColor = TextPrimary) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Did you know?", style = MaterialTheme.typography.labelLarge, color = TextPrimary.copy(alpha = 0.8f))
            Text(fact.text, style = MaterialTheme.typography.titleLarge)
            fact.source?.let { SourcePill(it.name, { onOpenLink(it.url) }, container = Color.Black.copy(alpha = 0.25f)) }
        }
    }
}

/** A titled group of facts, each with its source. Unsourced facts are set in italics. */
@Composable
fun SectionCard(
    title: String,
    facts: List<Fact>,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    titleColor: Color = TextPrimary,
    icon: ImageVector? = null,
) {
    Surface(modifier.fillMaxWidth(), shape = CardShape, color = Card, contentColor = TextPrimary) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                icon?.let { Icon(it, contentDescription = null, tint = titleColor, modifier = Modifier.size(18.dp)) }
                Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
            }
            facts.forEach { fact ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        fact.text,
                        style = MaterialTheme.typography.bodyLarge,
                        fontStyle = if (fact.source == null) FontStyle.Italic else FontStyle.Normal,
                        color = if (fact.source == null) TextSecondary else TextPrimary,
                    )
                    fact.source?.let { SourcePill(it.name, { onOpenLink(it.url) }) }
                }
            }
        }
    }
}

/** A short line on a card, for states with nothing else to show. */
@Composable
fun MessageCard(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Surface(modifier.fillMaxWidth(), shape = CardShape, color = Card, contentColor = TextSecondary) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(20.dp)) }
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** A placeholder card with a light sweeping across it, while trivia is being looked up. */
@Composable
fun ShimmerCard(modifier: Modifier = Modifier) {
    val sweep by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -400f,
        targetValue = 1400f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "sweep",
    )
    val brush = Brush.linearGradient(
        listOf(Raised, Color(0xFF3A3A3A), Raised),
        start = Offset(sweep, 0f),
        end = Offset(sweep + 400f, 0f),
    )
    Surface(modifier.fillMaxWidth(), shape = CardShape, color = Card) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Bar(0.4f, 16, brush)
            Bar(1f, 12, brush)
            Bar(0.92f, 12, brush)
            Bar(0.6f, 12, brush)
        }
    }
}

@Composable
private fun Bar(width: Float, height: Int, brush: Brush) {
    Box(Modifier.fillMaxWidth(width).height(height.dp).clip(RoundedCornerShape(4.dp)).background(brush))
}

/** Where a fact comes from; tapping opens the source. */
@Composable
fun SourcePill(name: String, onClick: () -> Unit, container: Color = Raised) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MaterialTheme.typography.labelSmall, color = TextPrimary)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}
