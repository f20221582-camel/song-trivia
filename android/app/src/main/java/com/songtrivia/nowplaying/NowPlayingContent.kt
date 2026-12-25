package com.songtrivia.nowplaying

import com.songtrivia.data.CachedSong
import com.songtrivia.detect.TrackInfo
import com.songtrivia.songpage.SongPageModel
import com.songtrivia.songpage.songPageModel

/** What the Now playing screen shows below the header. */
sealed interface NowPlayingContent {
    data object Nothing : NowPlayingContent
    data object Paused : NowPlayingContent
    data object NotConfigured : NowPlayingContent
    data object Looking : NowPlayingContent
    data object Unreachable : NowPlayingContent
    data class Page(val model: SongPageModel) : NowPlayingContent
}

/** A saved answer always wins; otherwise why there's nothing to show yet. */
fun nowPlayingContent(
    track: TrackInfo?,
    cached: CachedSong?,
    configured: Boolean,
    paused: Boolean,
    unreachableKey: String? = null,
): NowPlayingContent = when {
    cached != null -> NowPlayingContent.Page(songPageModel(cached))
    track == null -> NowPlayingContent.Nothing
    paused -> NowPlayingContent.Paused
    !configured -> NowPlayingContent.NotConfigured
    track.key == unreachableKey -> NowPlayingContent.Unreachable
    else -> NowPlayingContent.Looking
}
