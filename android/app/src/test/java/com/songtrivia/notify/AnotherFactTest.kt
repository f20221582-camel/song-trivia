package com.songtrivia.notify

import com.songtrivia.data.SongStore
import com.songtrivia.data.albumFact
import com.songtrivia.data.artistFact
import com.songtrivia.data.memoryDb
import com.songtrivia.data.readyWith
import com.songtrivia.data.songFact
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Another fact" may arrive after Android killed the app, so the next card comes from Room + the intent's ids. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnotherFactTest {
    private val db = memoryDb()
    private val store = SongStore(db.dao())

    @After fun close() = db.close()

    @Test fun nextCardComesFromStoreAndIntentIds() = runTest {
        store.save("k", readyWith(short = listOf(songFact, albumFact, artistFact)), 1)
        val (song, facts) = nextCard(store, "k", listOf(FactPicker.factId(artistFact), FactPicker.factId(songFact)), 1)!!
        assertEquals("Kandisa", song.title)
        assertEquals(listOf(artistFact, songFact), facts)
    }

    @Test fun idsTheSongNoLongerHasAreDropped() = runTest {
        store.save("k", readyWith(short = listOf(songFact)), 1)
        val (_, facts) = nextCard(store, "k", listOf("album|gone", FactPicker.factId(songFact)), 0)!!
        assertEquals(listOf(songFact), facts)
        assertNull(nextCard(store, "k", listOf("album|gone"), 0))
    }

    @Test fun unknownSongGivesNull() = runTest { assertNull(nextCard(store, "missing", listOf("song|x"), 0)) }
}
