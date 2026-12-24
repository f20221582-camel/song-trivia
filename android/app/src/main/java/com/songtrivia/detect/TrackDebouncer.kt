package com.songtrivia.detect

/**
 * Waits until a track has been playing continuously for [thresholdMs] before letting it through,
 * so skipping through a playlist doesn't trigger lookups. Never lets the same track through twice in a row
 * while its card is still up.
 *
 * Once nothing has been playing for [clearAfterMs] (paused, stopped or the music app closed),
 * [clearDue] says to remove the card. After that, resuming the same track shows it again.
 */
class TrackDebouncer(
    private val thresholdMs: Long = 5_000,
    private val clearAfterMs: Long = 2_000,
) {
    private var pending: TrackInfo? = null
    private var playingSinceMs: Long? = null
    private var lastEmittedKey: String? = null
    private var stoppedSinceMs: Long? = null
    // True while a card may be showing. Starts true so a card left from before a restart is cleared too.
    private var cardMayBeShowing = true

    fun onState(track: TrackInfo?, isPlaying: Boolean, nowMs: Long) {
        val playing = track != null && isPlaying
        stoppedSinceMs = if (playing) null else stoppedSinceMs ?: nowMs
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
        cardMayBeShowing = true
        return track
    }

    /**
     * True once when a different track has started while the last emitted track's card may be up:
     * remove it now, so the card never names a song that is no longer playing.
     */
    fun trackChangedAway(): Boolean {
        val track = pending ?: return false
        val last = lastEmittedKey ?: return false
        if (!cardMayBeShowing || track.key == last) return false
        cardMayBeShowing = false
        lastEmittedKey = null
        return true
    }

    /** True once when nothing has played for [clearAfterMs] and a card may be up: remove it. */
    fun clearDue(nowMs: Long): Boolean {
        val stopped = stoppedSinceMs ?: return false
        if (!cardMayBeShowing || nowMs - stopped < clearAfterMs) return false
        cardMayBeShowing = false
        lastEmittedKey = null
        return true
    }
}
