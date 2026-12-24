package com.songtrivia.songpage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.songtrivia.data.Fact

/**
 * The song page: sourced facts by section, each with a link to its source, then the unverified facts.
 * Not scrollable itself, so it can sit inside a screen that scrolls.
 */
@Composable
fun SongPage(model: SongPageModel, onOpenLink: (String) -> Unit, showHeading: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showHeading && model.heading.isNotEmpty()) {
            Text(model.heading, style = MaterialTheme.typography.headlineMedium)
            if (model.subtitle.isNotEmpty()) Text(model.subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        model.notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        model.quote?.let { q ->
            Text("“${q.text}”", style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = { onOpenLink(q.source.url) }) { Text("— ${q.source.name}") }
        }
        for (section in model.sections) {
            HorizontalDivider()
            Text(section.title, style = MaterialTheme.typography.titleMedium)
            section.facts.forEach { FactRow(it, onOpenLink) }
        }
        if (model.unverified.isNotEmpty()) {
            HorizontalDivider()
            Text(UNVERIFIED_TITLE, style = MaterialTheme.typography.titleMedium)
            model.unverified.forEach { FactRow(it, onOpenLink) }
        }
    }
}

@Composable
private fun FactRow(fact: Fact, onOpenLink: (String) -> Unit) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Text(
            fact.text,
            style = MaterialTheme.typography.bodyLarge,
            fontStyle = if (fact.source == null) FontStyle.Italic else FontStyle.Normal,
        )
        fact.source?.let { src ->
            TextButton(onClick = { onOpenLink(src.url) }) {
                Text(src.name, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
