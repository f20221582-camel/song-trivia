package com.songtrivia.songpage

import com.songtrivia.data.About
import com.songtrivia.data.CachedSong
import com.songtrivia.data.Fact
import com.songtrivia.data.Quote
import com.songtrivia.data.SongMeta
import com.songtrivia.data.TriviaResult

data class Section(val title: String, val facts: List<Fact>)

/** Everything the song page shows, worked out from the stored answer (design §2, "The song page"). */
data class SongPageModel(
    val heading: String,
    val subtitle: String,
    /** The first short fact, shown big at the top; the sections leave it out. */
    val hero: Fact?,
    val sections: List<Section>,
    val unverified: List<Fact>,
    val quote: Quote?,
    val notice: String?,
)

const val UNVERIFIED_TITLE = "From the AI's own knowledge (unverified)"

private val SECTION_TITLES = mapOf(
    About.SONG to "About the song",
    About.ALBUM to "About the album",
    About.ARTIST to "About the artist",
)

fun songPageModel(cached: CachedSong): SongPageModel = when (val r = cached.result) {
    is TriviaResult.Ready -> {
        val hero = r.short.firstOrNull()
        val sections = About.entries.mapNotNull { about ->
            val facts = (r.short + r.deep).filter { it.about == about && it.text != hero?.text }.distinctBy { it.text }
            if (facts.isEmpty()) null else Section(SECTION_TITLES.getValue(about), facts)
        }
        SongPageModel(r.song.title, subtitle(r.song), hero, sections, r.unverified, quote = null, notice = null)
    }
    is TriviaResult.AiUnavailable -> SongPageModel(
        r.song.title, subtitle(r.song), null, emptyList(), emptyList(), r.quote,
        notice = "Trivia will be written the next time this song plays.",
    )
    TriviaResult.NoMatch, is TriviaResult.Error -> SongPageModel(
        "", "", null, emptyList(), emptyList(), null, notice = "No trivia found for this song.",
    )
}

/** "Artist · Album (Year)", leaving out whatever is missing. */
private fun subtitle(s: SongMeta): String {
    val year = s.year?.let { "($it)" }
    val album = listOfNotNull(s.album, year).joinToString(" ").ifEmpty { null }
    return listOfNotNull(s.artist, album).joinToString(" · ")
}
