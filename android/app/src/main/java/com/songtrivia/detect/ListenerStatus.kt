package com.songtrivia.detect

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-process status shared between the listener service and the UI. */
object ListenerStatus {
    private val _connected = MutableStateFlow(false)
    private val _nowPlaying = MutableStateFlow<TrackInfo?>(null)

    /** True between onListenerConnected and onListenerDisconnected. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** The picked track, updated immediately (no debounce). */
    val nowPlaying: StateFlow<TrackInfo?> = _nowPlaying.asStateFlow()

    fun setConnected(value: Boolean) { _connected.value = value }
    fun setNowPlaying(track: TrackInfo?) { _nowPlaying.value = track }
}
