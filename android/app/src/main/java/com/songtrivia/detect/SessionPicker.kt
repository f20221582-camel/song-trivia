package com.songtrivia.detect

/** One media session as seen at a moment: its track (if any), whether it's playing, and since when. */
data class SessionSnapshot(
    val track: TrackInfo?,
    val isPlaying: Boolean,
    val playingSinceMs: Long?,
)

object SessionPicker {
    /** The most recently started session that is playing a recognisable track, or null. */
    fun pick(sessions: List<SessionSnapshot>): SessionSnapshot? =
        sessions
            .filter { it.isPlaying && it.track != null }
            .maxByOrNull { it.playingSinceMs ?: Long.MIN_VALUE }
}
