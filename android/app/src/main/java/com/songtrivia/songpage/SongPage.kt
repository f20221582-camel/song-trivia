package com.songtrivia.songpage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.songtrivia.data.About
import com.songtrivia.data.Fact
import com.songtrivia.ui.components.HeroCard
import com.songtrivia.ui.components.MessageCard
import com.songtrivia.ui.components.SectionCard
import com.songtrivia.ui.theme.TextHint

/**
 * The song's trivia as cards: the hero fact on the cover's [colour], then a card per section, then the
 * unverified facts. Not scrollable itself, so it can sit inside a screen that scrolls.
 */
@Composable
fun SongPage(model: SongPageModel, colour: Color, onOpenLink: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        model.notice?.let { MessageCard(it) }
        model.quote?.let { q -> SectionCard("From ${q.source.name}", listOf(Fact("“${q.text}”", About.SONG, q.source)), onOpenLink) }
        model.hero?.let { HeroCard(it, colour, onOpenLink) }
        model.sections.forEach { SectionCard(it.title, it.facts, onOpenLink) }
        if (model.unverified.isNotEmpty()) {
            SectionCard(UNVERIFIED_TITLE, model.unverified, onOpenLink, titleColor = TextHint, icon = Icons.Outlined.Info)
        }
    }
}
