package com.songtrivia.notify

import com.songtrivia.data.Fact
import com.songtrivia.data.SongMeta

/** What the notification shows for one fact. [index] is the fact shown; [nextIndex] is the one "Another fact" moves to. */
data class CardContent(val title: String, val text: String, val showAnother: Boolean, val index: Int, val nextIndex: Int)

/** [facts] must not be empty; [index] wraps around. */
fun cardContent(song: SongMeta, facts: List<Fact>, index: Int): CardContent {
    val i = Math.floorMod(index, facts.size)
    return CardContent(
        title = "${song.title} · ${song.artist}",
        text = facts[i].text,
        showAnother = facts.size > 1,
        index = i,
        nextIndex = (i + 1) % facts.size,
    )
}
