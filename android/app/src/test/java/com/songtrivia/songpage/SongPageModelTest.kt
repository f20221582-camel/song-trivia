package com.songtrivia.songpage

import com.songtrivia.data.About
import com.songtrivia.data.CachedSong
import com.songtrivia.data.Fact
import com.songtrivia.data.Quote
import com.songtrivia.data.SongMeta
import com.songtrivia.data.SourceRef
import com.songtrivia.data.TriviaResult
import com.songtrivia.data.kandisa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongPageModelTest {
    private val src = SourceRef("Wikipedia", "https://w")
    private val s1 = Fact("An ancient prayer", About.SONG, src)
    private val d2 = Fact("Sold a guitar", About.ARTIST, src)
    private val u = Fact("Maybe true", About.ALBUM, null)

    private fun page(result: TriviaResult) = songPageModel(CachedSong("k", result, 1, 1))

    @Test fun groupsFactsSongAlbumArtistAndDedupes() {
        val m = page(TriviaResult.Ready(kandisa, short = listOf(s1), deep = listOf(d2, s1.copy()), unverified = emptyList()))
        assertEquals(s1, m.hero)
        assertEquals(listOf(Section("About the artist", listOf(d2))), m.sections)
        assertEquals("Kandisa", m.heading)
        assertNull(m.notice)
    }

    @Test fun heroIsFirstShortFactAndLeavesTheSections() {
        val m = page(TriviaResult.Ready(kandisa, short = listOf(s1), deep = listOf(d2), unverified = emptyList()))
        assertEquals(s1, m.hero)
        assertEquals(listOf(Section("About the artist", listOf(d2))), m.sections)
    }

    @Test fun noShortFactsNoHero() =
        assertNull(page(TriviaResult.Ready(kandisa, short = emptyList(), deep = emptyList(), unverified = listOf(u))).hero)

    @Test fun otherResultsHaveNoHero() = assertNull(page(TriviaResult.NoMatch).hero)

    @Test fun subtitleSkipsMissingParts() {
        assertEquals("Indian Ocean · Kandisa (2000)", page(TriviaResult.Ready(kandisa, listOf(s1), emptyList(), emptyList())).subtitle)
        val bare = SongMeta("Kandisa", "Indian Ocean", null, null)
        assertEquals("Indian Ocean", page(TriviaResult.Ready(bare, listOf(s1), emptyList(), emptyList())).subtitle)
    }

    @Test fun unverifiedOnlySongStillHasAPage() {
        val m = page(TriviaResult.Ready(kandisa, short = emptyList(), deep = emptyList(), unverified = listOf(u)))
        assertTrue(m.sections.isEmpty())
        assertEquals(listOf(u), m.unverified)
        assertNull(m.notice)
    }

    @Test fun aiUnavailableShowsTheQuote() {
        val q = Quote("Kandisa is a song.", src)
        val m = page(TriviaResult.AiUnavailable(kandisa, q))
        assertEquals(q, m.quote)
        assertTrue(m.sections.isEmpty())
        assertEquals("Trivia will be written the next time this song plays.", m.notice)
    }

    @Test fun noMatchSaysSo() = assertEquals("No trivia found for this song.", page(TriviaResult.NoMatch).notice)
}
