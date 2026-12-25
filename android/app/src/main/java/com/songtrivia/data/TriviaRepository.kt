package com.songtrivia.data

import com.songtrivia.detect.TrackInfo
import java.io.IOException

/**
 * Finds trivia for a track: the phone's copy first, then the server (design §4, "Phone side").
 * [api] is null when the app has no server configured. Returns null when there's nothing to show.
 */
class TriviaRepository(
    private val store: SongStore,
    private val api: TriviaApi?,
    private val now: () -> Long,
    /** Told the song's key when a server attempt failed and the phone has nothing to show; null once it has. */
    private val onUnreachable: (String?) -> Unit = {},
) {
    suspend fun lookup(track: TrackInfo): TriviaResult? {
        val key = track.key
        val cached = store.cached(key)
        val age = cached?.let { now() - it.fetchedAt }

        if (cached != null && age != null) {
            if (cached.result is TriviaResult.Ready && age < READY_FRESH_MS) return touched(key, cached.result)
            if (cached.result is TriviaResult.NoMatch && age < NO_MATCH_FRESH_MS) return cached.result
        }
        if (api == null) return cached?.result?.let { touched(key, it) }

        val fresh = try {
            api.fetch(track)
        } catch (e: IOException) {
            null
        }
        // A weaker answer (AI down, or nothing found while MusicBrainz is busy) never replaces good facts:
        // keep them, and leave them stale so the next play asks again.
        val weaker = fresh is TriviaResult.AiUnavailable || fresh is TriviaResult.NoMatch
        if (fresh != null && fresh !is TriviaResult.Error && !(weaker && cached?.result is TriviaResult.Ready)) {
            store.save(key, fresh, now())
            onUnreachable(null)
            return fresh
        }
        // Server unreachable or failing: fall back to whatever answer the phone already has.
        val fallback = cached?.result?.takeIf { it is TriviaResult.Ready || it is TriviaResult.AiUnavailable }
        onUnreachable(if (fallback == null && (fresh == null || fresh is TriviaResult.Error)) key else null)
        return fallback?.let { touched(key, it) }
    }

    private suspend fun touched(key: String, result: TriviaResult): TriviaResult {
        store.touch(key, now())
        return result
    }

    companion object {
        // Short on purpose: the server keeps degraded answers for an hour (or not at all) but sends no
        // signal saying so, and asking it again is a cheap cache read. Offline plays still use any age.
        const val READY_FRESH_MS = 7L * 24 * 60 * 60 * 1000
        const val NO_MATCH_FRESH_MS = 1L * 24 * 60 * 60 * 1000
    }
}
