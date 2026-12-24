package com.songtrivia.data

import com.songtrivia.data.db.TriviaDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SongStoreTest {
    private val db: TriviaDatabase = memoryDb()
    private val store = SongStore(db.dao())
    private val readyResult = readyWith()

    @After fun close() = db.close()

    @Test fun savesAndRebuildsReady() = runTest {
        store.save("io|kandisa", readyResult, nowMs = 1_000)
        val c = store.cached("io|kandisa")!!
        assertEquals(readyResult, c.result)
        assertEquals(1_000L, c.fetchedAt)
        assertEquals(1_000L, c.lastPlayedAt)
    }

    @Test fun resavingReplacesOldFacts() = runTest {
        store.save("k", readyResult, 1)
        store.save("k", readyResult.copy(short = emptyList()), 2)
        assertEquals(emptyList<Fact>(), (store.cached("k")!!.result as TriviaResult.Ready).short)
    }

    @Test fun aiUnavailableKeepsTheQuote() = runTest {
        val a = TriviaResult.AiUnavailable(SongMeta("T", "A", null, null), Quote("Q.", SourceRef("Wikipedia", "https://w")))
        store.save("k", a, 5)
        assertEquals(a, store.cached("k")!!.result)
    }

    @Test fun errorIsNotStored() = runTest {
        store.save("k", TriviaResult.Error("x"), 5)
        assertNull(store.cached("k"))
    }

    @Test fun historyIsNewestFirstAndSkipsNoMatch() = runTest {
        store.save("old", readyResult, 1)
        store.save("new", readyResult, 2)
        store.save("pod", TriviaResult.NoMatch, 3)
        store.touch("old", 9)
        assertEquals(listOf("old", "new"), store.history().first().map { it.key })
        assertEquals(TriviaResult.NoMatch, store.cached("pod")!!.result)
    }

    @Test fun shownTimesPersist() = runTest {
        store.markShown("artist|x", 10)
        store.markShown("artist|x", 20)
        assertEquals(mapOf("artist|x" to 20L), store.lastShown(listOf("artist|x", "song|y")))
    }

    @Test fun songFlowFollowsSaves() = runTest {
        assertNull(store.song("k").first())
        store.save("k", readyResult, 1)
        assertEquals(readyResult, store.song("k").first()!!.result)
    }
}
