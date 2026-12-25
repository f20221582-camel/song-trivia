package com.songtrivia

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationTest {
    @Test fun notificationSongKeyOpensThatSong() = assertEquals(Screen.Song("io|kandisa"), screenForIntent("io|kandisa"))

    @Test fun noKeyOpensNowPlaying() {
        assertEquals(Screen.NowPlaying, screenForIntent(null))
        assertEquals(Screen.NowPlaying, screenForIntent(" "))
    }

    @Test fun screensSurviveRotation() {
        for (s in listOf(Screen.NowPlaying, Screen.Song("indian ocean|kandisa"))) {
            assertEquals(s, screenFromRoute(s.toRoute()))
        }
        assertEquals(Screen.NowPlaying, screenFromRoute("junk"))
    }

    @Test fun oldHistoryRouteOpensNowPlaying() = assertEquals(Screen.NowPlaying, screenFromRoute("history"))
}
