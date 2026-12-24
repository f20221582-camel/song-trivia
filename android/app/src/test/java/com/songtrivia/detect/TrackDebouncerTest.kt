package com.songtrivia.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test fun pauseLongerThanGraceClearsOnce() {
        val d = TrackDebouncer()
        d.onState(a, true, 0); assertEquals(a, d.due(5_000))
        d.onState(null, false, 6_000) // paused: nothing playing
        assertFalse(d.clearDue(7_999))
        assertTrue(d.clearDue(8_000))
        assertFalse(d.clearDue(9_000))
    }

    @Test fun resumingAfterClearShowsTheSameTrackAgain() {
        val d = TrackDebouncer()
        d.onState(a, true, 0); d.due(5_000)
        d.onState(null, false, 6_000); assertTrue(d.clearDue(8_000))
        d.onState(a, true, 10_000)
        assertNull(d.due(14_999))
        assertEquals(a, d.due(15_000))
    }

    @Test fun briefBlipDoesNotClear() {
        val d = TrackDebouncer()
        d.onState(a, true, 0); d.due(5_000)
        d.onState(null, false, 6_000)
        d.onState(a, true, 7_000) // buffering hiccup, back within the grace period
        assertFalse(d.clearDue(9_000))
    }

    @Test fun playingNeverClears() {
        val d = TrackDebouncer()
        d.onState(a, true, 0); d.due(5_000)
        assertFalse(d.clearDue(100_000))
    }

    @Test fun cardLeftFromBeforeARestartIsCleared() {
        val d = TrackDebouncer() // e.g. listener reconnected while a card was up
        d.onState(null, false, 0)
        assertTrue(d.clearDue(2_000))
    }

    @Test fun changingTrackClearsTheOldCardOnce() {
        val d = TrackDebouncer()
        d.onState(a, true, 0); assertEquals(a, d.due(5_000))
        assertFalse(d.trackChangedAway())
        d.onState(b, true, 6_000)
        assertTrue(d.trackChangedAway()) // A's card must go as soon as B starts, not 5 s later
        assertFalse(d.trackChangedAway())
        assertEquals(b, d.due(11_000))
    }

    @Test fun returningToTheClearedTrackShowsItAgain() {
        val d = TrackDebouncer()
        d.onState(a, true, 0); d.due(5_000)
        d.onState(b, true, 6_000); d.trackChangedAway()
        d.onState(a, true, 7_000) // skipped back before B was due
        assertEquals(a, d.due(12_000))
    }

    @Test fun noCardMeansNothingToClearOnChange() {
        val d = TrackDebouncer()
        d.onState(a, true, 0)
        d.onState(b, true, 1_000)
        assertFalse(d.trackChangedAway())
    }
}
