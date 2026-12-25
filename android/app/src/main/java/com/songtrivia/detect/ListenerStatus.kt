package com.songtrivia.detect

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-process status shared between the listener service and the UI. */
object ListenerStatus {
    private val _connected = MutableStateFlow(false)
    private val _nowPlaying = MutableStateFlow<TrackInfo?>(null)
    private val _art = MutableStateFlow<Bitmap?>(null)

    /** True between onListenerConnected and onListenerDisconnected. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** The picked track, updated immediately (no debounce). */
    val nowPlaying: StateFlow<TrackInfo?> = _nowPlaying.asStateFlow()

    /** The picked session's cover, set together with [nowPlaying] (null when the player sends none). */
    val art: StateFlow<Bitmap?> = _art.asStateFlow()

    fun setConnected(value: Boolean) { _connected.value = value }
    fun setNowPlaying(track: TrackInfo?, art: Bitmap?) {
        _art.value = if (track == null) null else art
        _nowPlaying.value = track
    }
}
