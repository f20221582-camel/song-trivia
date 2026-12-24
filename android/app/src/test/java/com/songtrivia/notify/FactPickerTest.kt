package com.songtrivia.notify

import com.songtrivia.data.About
import com.songtrivia.data.Fact
import com.songtrivia.data.SourceRef
import org.junit.Assert.assertEquals
import org.junit.Test

class FactPickerTest {
    private val day = 24 * 60 * 60 * 1000L
    private val src = SourceRef("Wikipedia", "https://w")
    private val s1 = Fact("s1", About.SONG, src)
    private val al = Fact("al", About.ALBUM, src)
    private val ar = Fact("ar", About.ARTIST, src)
    private val now = 100 * day

    @Test fun songFactsLeadThenUnseenAlbumAndArtistFacts() =
        assertEquals(listOf(s1, al, ar), FactPicker.order(listOf(s1, al, ar), emptyMap(), now))

    @Test fun songFactsStayEvenIfShownRecently() =
        assertEquals(listOf(s1), FactPicker.order(listOf(s1, al), mapOf("song|s1" to now - day, "album|al" to now - day), now))

    @Test fun albumAndArtistFactsShownInTheLast7DaysAreSkipped() =
        assertEquals(listOf(ar), FactPicker.order(listOf(al, ar), mapOf("album|al" to now - 6 * day, "artist|ar" to now - 8 * day), now))

    @Test fun allRecentlyShownFallsBackToTheLeastRecentlyShownOne() =
        assertEquals(listOf(al), FactPicker.order(listOf(al, ar), mapOf("album|al" to now - 5 * day, "artist|ar" to now - day), now))

    @Test fun anyInputOrderComesOutSongAlbumArtist() =
        assertEquals(listOf(s1, al, ar), FactPicker.order(listOf(ar, al, s1), emptyMap(), now))

    @Test fun noFactsMeansNothing() = assertEquals(emptyList<Fact>(), FactPicker.order(emptyList(), emptyMap(), now))

    @Test fun factIdIsAboutAndText() = assertEquals("artist|ar", FactPicker.factId(ar))
}
