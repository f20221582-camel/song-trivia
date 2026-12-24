package com.songtrivia.detect

/**
 * Waits until a track has been playing continuously for [thresholdMs] before letting it through,
 * so skipping through a playlist doesn't trigger lookups. Never lets the same track through twice in a row.
 */
class TrackDebouncer(private val thresholdMs: Long = 5_000) {
    private var pending: TrackInfo? = null
    private var playingSinceMs: Long? = null
    private var lastEmittedKey: String? = null

    fun onState(track: TrackInfo?, isPlaying: Boolean, nowMs: Long) {
        if (track == null) {
            pending = null
            playingSinceMs = null
            return
        }
        val sameTrack = pending?.key == track.key
        pending = track // keep the latest metadata for this key
        playingSinceMs = when {
            !isPlaying -> null
            sameTrack && playingSinceMs != null -> playingSinceMs
            else -> nowMs
        }
    }

    /** Returns the pending track once it has played long enough, and marks it as emitted. */
    fun due(nowMs: Long): TrackInfo? {
        val track = pending ?: return null
        val since = playingSinceMs ?: return null
        if (track.key == lastEmittedKey || nowMs - since < thresholdMs) return null
        lastEmittedKey = track.key
        return track
    }
}
