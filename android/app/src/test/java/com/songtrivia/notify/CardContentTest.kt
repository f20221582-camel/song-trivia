package com.songtrivia.notify

import com.songtrivia.data.SongMeta
import com.songtrivia.data.albumFact
import com.songtrivia.data.songFact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardContentTest {
    private val song = SongMeta("Kandisa", "Indian Ocean", null, null)
    private val f1 = songFact
    private val f2 = albumFact

    @Test fun titleAndFirstFact() {
        val c = cardContent(song, listOf(f1, f2), 0)
        assertEquals("Kandisa · Indian Ocean", c.title)
        assertEquals(f1.text, c.text)
        assertTrue(c.showAnother)
        assertEquals(1, c.nextIndex)
    }

    @Test fun indexWraps() {
        val c = cardContent(song, listOf(f1, f2), 2)
        assertEquals(f1.text, c.text)
        assertEquals(0, c.index)
    }

    @Test fun oneFactHasNoAnotherButton() = assertFalse(cardContent(song, listOf(f1), 0).showAnother)
}
