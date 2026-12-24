package com.songtrivia.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackDebouncerTest {
    private val a = TrackInfo.from("A", "Artist", null, null, "pkg")!!
    private val b = TrackInfo.from("B", "Artist", null, null, "pkg")!!

    @Test fun emitsAfterFiveSecondsOfPlay() {
        val d = TrackDebouncer()
        d.onState(a, true, 0)
        assertNull(d.due(4_999))
        assertEquals(a, d.due(5_000))
    }

    @Test fun sameTrackNeverEmitsTwiceInARow() {
        val d = TrackDebouncer()
        d.onState(a, true, 0); d.due(5_000)
        assertNull(d.due(10_000))
        d.onState(a, false, 300_000); d.onState(a, true, 301_000) // looped / replayed
        assertNull(d.due(400_000))
    }

    @Test fun skippedTrackIsNeverEmitted() {
        val d = TrackDebouncer()
        d.onState(a, true, 0)
        d.onState(b, true, 3_000)
        assertNull(d.due(5_000))
        assertEquals(b, d.due(8_000))
    }

    @Test fun pauseRestartsTheTimer() {
        val d = TrackDebouncer()
        d.onState(a, true, 0)
        d.onState(a, false, 3_000)
        d.onState(a, true, 4_000)
        assertNull(d.due(8_999))
        assertEquals(a, d.due(9_000))
    }

    @Test fun metadataResendDoesNotResetTimer() {
        val d = TrackDebouncer()
        d.onState(a, true, 0)
        val withAlbum = a.copy(album = "Kandisa")
        d.onState(withAlbum, true, 2_000)
        assertEquals(withAlbum, d.due(5_000))
    }

    @Test fun returningToEarlierTrackEmitsAgain() {
        val d = TrackDebouncer()
        d.onState(a, true, 0);      assertEquals(a, d.due(5_000))
        d.onState(b, true, 6_000);  assertEquals(b, d.due(11_000))
        d.onState(a, true, 12_000); assertEquals(a, d.due(17_000))
    }

    @Test fun nullTrackEmitsNothing() {
        val d = TrackDebouncer()
        d.onState(null, true, 0)
        assertNull(d.due(10_000))
    }
}
