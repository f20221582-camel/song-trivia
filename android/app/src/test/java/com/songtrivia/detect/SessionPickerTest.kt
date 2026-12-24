package com.songtrivia.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionPickerTest {
    private fun t(title: String) = TrackInfo.from(title, "Artist", null, null, "pkg")!!

    @Test fun nothingPlayingGivesNull() {
        assertNull(SessionPicker.pick(listOf(SessionSnapshot(t("A"), false, 100))))
        assertNull(SessionPicker.pick(emptyList()))
    }

    @Test fun singlePlayingSessionIsPicked() {
        val s = SessionSnapshot(t("A"), true, 100)
        assertEquals(s, SessionPicker.pick(listOf(s)))
    }

    @Test fun mostRecentlyStartedPlayingSessionWins() {
        val older = SessionSnapshot(t("A"), true, 100)
        val newer = SessionSnapshot(t("B"), true, 200)
        assertEquals(newer, SessionPicker.pick(listOf(older, newer)))
        assertEquals(newer, SessionPicker.pick(listOf(newer, older)))
    }

    @Test fun playingSessionWithoutTrackIsIgnored() {
        val noTrack = SessionSnapshot(null, true, 300)
        val music = SessionSnapshot(t("A"), true, 100)
        assertEquals(music, SessionPicker.pick(listOf(noTrack, music)))
    }
}
