package com.songtrivia.notify

import com.songtrivia.data.Fact
import com.songtrivia.data.SongMeta
import com.songtrivia.data.TriviaResult
import com.songtrivia.data.albumFact
import com.songtrivia.data.kandisa
import com.songtrivia.data.readyWith
import com.songtrivia.data.songFact
import com.songtrivia.detect.TrackInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TriviaCoordinatorTest {
    private data class Shown(val songKey: String, val song: SongMeta, val factIds: List<String>, val facts: List<Fact>, val index: Int)

    private val events = mutableListOf<String>()
    private val card = object : Card {
        val shown = mutableListOf<Shown>()
        override fun show(songKey: String, song: SongMeta, factIds: List<String>, facts: List<Fact>, index: Int) {
            events += "show"; shown += Shown(songKey, song, factIds, facts, index)
        }
        override fun clear() { events += "clear" }
    }
    private val marked = mutableListOf<String>()
    private var paused = false
    private var lookups = 0

    private val trackA = TrackInfo.from("Kandisa", "Indian Ocean", null, null, "pkg")!!
    private val trackB = TrackInfo.from("Bandeh", "Indian Ocean", null, null, "pkg")!!

    private fun coordinator(lookup: suspend (TrackInfo) -> TriviaResult?) = TriviaCoordinator(
        lookup = { t -> lookups++; events += "lookup"; lookup(t) },
        lastShown = { emptyMap() },
        markShown = { marked += it },
        card = card,
        isPaused = { paused },
        now = { 1_000L },
    )

    @Test fun readyPostsOrderedFactsAndMarksTheFirstShown() = runTest {
        coordinator { readyWith(short = listOf(albumFact, songFact)) }.onTrackReady(trackA)
        val s = card.shown.single()
        assertEquals(trackA.key, s.songKey)
        assertEquals(kandisa, s.song)
        assertEquals(listOf(songFact, albumFact), s.facts)
        assertEquals(s.facts.map(FactPicker::factId), s.factIds)
        assertEquals(0, s.index)
        assertEquals(listOf(FactPicker.factId(songFact)), marked)
    }

    @Test fun unpausingShowsTheCardForTheSongPlaying() = runTest {
        coordinator { readyWith(short = listOf(songFact)) }.onUnpaused(trackA)
        assertEquals(trackA.key, card.shown.single().songKey)
    }

    @Test fun unpausingWithNothingPlayingDoesNothing() = runTest {
        coordinator { readyWith(short = listOf(songFact)) }.onUnpaused(null)
        assertEquals(0, lookups)
        assertTrue(card.shown.isEmpty())
    }

    @Test fun readyWithNoSourcedFactsPostsNothing() = runTest {
        coordinator { readyWith(short = emptyList()) }.onTrackReady(trackA)
        assertTrue(card.shown.isEmpty())
        assertTrue("clear" in events)
        assertTrue(marked.isEmpty())
    }

    @Test fun noMatchAiUnavailableAndNullPostNothing() = runTest {
        for (r in listOf(TriviaResult.NoMatch, TriviaResult.AiUnavailable(kandisa, null), null)) {
            coordinator { r }.onTrackReady(trackA)
        }
        assertEquals(3, lookups)
        assertTrue(card.shown.isEmpty())
    }

    @Test fun newTrackClearsTheOldCardFirst() = runTest {
        coordinator { readyWith() }.onTrackReady(trackA)
        assertEquals(listOf("clear", "lookup", "show"), events)
    }

    @Test fun staleLookupIsNotPosted() = runTest {
        val gate = CompletableDeferred<TriviaResult?>()
        val c = coordinator { gate.await() }
        val job = launch { c.onTrackReady(trackA) }
        runCurrent()
        c.onPlaybackStopped() // stopped while the server was still answering
        gate.complete(readyWith())
        job.join()
        assertTrue(card.shown.isEmpty())
        assertTrue(marked.isEmpty())
    }

    @Test fun olderTrackFinishingLateDoesNotReplaceTheNewerCard() = runTest {
        val gateA = CompletableDeferred<TriviaResult?>()
        val c = coordinator { t -> if (t == trackA) gateA.await() else readyWith(short = listOf(albumFact)) }
        val jobA = launch { c.onTrackReady(trackA) }
        runCurrent()
        c.onTrackReady(trackB)
        gateA.complete(readyWith(short = listOf(songFact)))
        jobA.join()
        assertEquals(listOf(trackB.key), card.shown.map { it.songKey })
    }

    @Test fun pausedDoesNothing() = runTest {
        paused = true
        coordinator { readyWith() }.onTrackReady(trackA)
        assertEquals(0, lookups)
        assertTrue(card.shown.isEmpty())
    }

    @Test fun pausingDuringTheLookupPostsNothing() = runTest {
        val gate = CompletableDeferred<TriviaResult?>()
        val c = coordinator { gate.await() }
        val job = launch { c.onTrackReady(trackA) }
        runCurrent()
        paused = true
        gate.complete(readyWith())
        job.join()
        assertTrue(card.shown.isEmpty())
    }
}
