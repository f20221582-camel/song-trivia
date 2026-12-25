package com.songtrivia.nowplaying

import com.songtrivia.data.CachedSong
import com.songtrivia.data.TriviaResult
import com.songtrivia.detect.TrackInfo
import com.songtrivia.songpage.songPageModel
import org.junit.Assert.assertEquals
import org.junit.Test

class NowPlayingContentTest {
    private val track = TrackInfo.from("Kandisa", "Indian Ocean", "Kandisa", null, "pkg")!!
    private val cached = CachedSong(track.key, TriviaResult.NoMatch, 1, 1)

    @Test fun cachedShowsThePage() =
        assertEquals(NowPlayingContent.Page(songPageModel(cached)), nowPlayingContent(track, cached, configured = true, paused = false))

    @Test fun cachedWinsOverPaused() =
        assertEquals(NowPlayingContent.Page(songPageModel(cached)), nowPlayingContent(track, cached, configured = false, paused = true))

    @Test fun noTrackNotPausedIsNothing() =
        assertEquals(NowPlayingContent.Nothing, nowPlayingContent(null, null, configured = true, paused = false))

    @Test fun noTrackPausedIsStillNothing() =
        assertEquals(NowPlayingContent.Nothing, nowPlayingContent(null, null, configured = true, paused = true))

    @Test fun pausedWithTrack() =
        assertEquals(NowPlayingContent.Paused, nowPlayingContent(track, null, configured = true, paused = true))

    @Test fun notConfigured() =
        assertEquals(NowPlayingContent.NotConfigured, nowPlayingContent(track, null, configured = false, paused = false))

    @Test fun otherwiseLooking() =
        assertEquals(NowPlayingContent.Looking, nowPlayingContent(track, null, configured = true, paused = false))

    @Test fun unreachableForThisSong() =
        assertEquals(NowPlayingContent.Unreachable, nowPlayingContent(track, null, configured = true, paused = false, unreachableKey = track.key))

    @Test fun unreachableForAnotherSongStillLooks() =
        assertEquals(NowPlayingContent.Looking, nowPlayingContent(track, null, configured = true, paused = false, unreachableKey = "x|y"))

    @Test fun pausedWinsOverUnreachable() =
        assertEquals(NowPlayingContent.Paused, nowPlayingContent(track, null, configured = true, paused = true, unreachableKey = track.key))
}
