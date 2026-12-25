package com.songtrivia.notify

import com.songtrivia.data.Fact
import com.songtrivia.data.SongMeta
import com.songtrivia.data.TriviaResult
import com.songtrivia.detect.TrackInfo
import java.util.concurrent.atomic.AtomicInteger

/** The notification card, as the coordinator sees it. */
interface Card {
    fun show(songKey: String, song: SongMeta, factIds: List<String>, facts: List<Fact>, index: Int)
    fun clear()
}

/**
 * Decides when the card appears and goes (design §2). A card only appears once facts are ready; every
 * new track or stop bumps a generation, so a lookup that finishes late never posts over a newer song.
 */
class TriviaCoordinator(
    private val lookup: suspend (TrackInfo) -> TriviaResult?,
    private val lastShown: suspend (List<String>) -> Map<String, Long>,
    private val markShown: suspend (String) -> Unit,
    private val card: Card,
    private val isPaused: () -> Boolean,
    private val now: () -> Long,
) {
    private val generation = AtomicInteger()

    suspend fun onTrackReady(track: TrackInfo) {
        if (isPaused()) return
        val gen = generation.incrementAndGet()
        card.clear()
        val ready = lookup(track) as? TriviaResult.Ready ?: return
        if (ready.short.isEmpty()) return
        val ordered = FactPicker.order(ready.short, lastShown(ready.short.map(FactPicker::factId)), now())
        if (ordered.isEmpty() || generation.get() != gen || isPaused()) return
        val ids = ordered.map(FactPicker::factId)
        card.show(track.key, ready.song, ids, ordered, 0)
        markShown(ids.first())
    }

    /** "Pause Song Trivia" was turned off: look up the song already playing, as if it had just started. */
    suspend fun onUnpaused(current: TrackInfo?) {
        if (current != null) onTrackReady(current)
    }

    /** Playback stopped, or the app was paused: drop the card and any lookup still running. */
    fun onPlaybackStopped() {
        generation.incrementAndGet()
        card.clear()
    }
}
