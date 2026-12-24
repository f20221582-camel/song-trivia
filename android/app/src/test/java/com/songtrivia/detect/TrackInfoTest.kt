package com.songtrivia.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackInfoTest {
    @Test fun trimsFieldsAndBuildsLowercaseKey() {
        val t = TrackInfo.from(" Kandisa ", "Indian Ocean ", " Kandisa", 412_000, "com.spotify.music")!!
        assertEquals("Kandisa", t.title)
        assertEquals("Indian Ocean", t.artist)
        assertEquals("Kandisa", t.album)
        assertEquals("indian ocean|kandisa", t.key)
    }

    @Test fun blankArtistIsNotATrack() {
        assertNull(TrackInfo.from("Some video", "  ", null, null, "com.google.android.youtube"))
        assertNull(TrackInfo.from("Some video", null, null, null, "com.google.android.youtube"))
    }

    @Test fun blankTitleIsNotATrack() {
        assertNull(TrackInfo.from(null, "Indian Ocean", null, null, "x"))
    }

    @Test fun blankAlbumAndNonPositiveDurationBecomeNull() {
        val t = TrackInfo.from("Jhini", "Indian Ocean", "  ", 0, "x")!!
        assertNull(t.album)
        assertNull(t.durationMs)
    }

    @Test fun fallsBackToAlbumArtistWhenArtistMissing() {
        val t = TrackInfo.from("Kandisa", null, "Kandisa", null, "pkg", albumArtist = "Indian Ocean")!!
        assertEquals("Indian Ocean", t.artist)
    }

    @Test fun artistWinsOverAlbumArtist() {
        val t = TrackInfo.from("Kandisa", "Indian Ocean", null, null, "pkg", albumArtist = "Various Artists")!!
        assertEquals("Indian Ocean", t.artist)
    }
}
