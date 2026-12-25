package com.songtrivia.data

import com.songtrivia.data.db.TriviaDatabase
import com.songtrivia.detect.TrackInfo
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TriviaRepositoryTest {
    private val day = 24 * 60 * 60 * 1000L
    private val db: TriviaDatabase = memoryDb()
    private val store = SongStore(db.dao())
    private val track = TrackInfo.from("Kandisa", "Indian Ocean", "Kandisa", null, "pkg")!!
    private val key = track.key
    private var now = 100 * day

    private var calls = 0
    private var next: () -> TriviaResult = { error("server not expected") }
    private val api = TriviaApi { calls++; next() }

    private fun repo(api: TriviaApi? = this.api) = TriviaRepository(store, api, { now })
    private val oldReady = readyWith()
    private val newReady = readyWith(short = listOf(albumFact))
    private val aiDown = TriviaResult.AiUnavailable(kandisa, null)

    @After fun close() = db.close()

    @Test fun freshReadyComesFromThePhoneWithoutCallingTheServer() = runTest {
        store.save(key, oldReady, now - 6 * day)
        assertEquals(oldReady, repo().lookup(track))
        assertEquals(0, calls)
        assertEquals(now, store.cached(key)!!.lastPlayedAt)
    }

    @Test fun staleReadyIsRefreshedFromTheServer() = runTest {
        store.save(key, oldReady, now - 31 * day)
        next = { newReady }
        assertEquals(newReady, repo().lookup(track))
        assertEquals(1, calls)
        assertEquals(newReady, store.cached(key)!!.result)
        assertEquals(now, store.cached(key)!!.fetchedAt)
    }

    @Test fun aiUnavailableIsAlwaysRetried() = runTest {
        store.save(key, aiDown, now - 60_000)
        next = { newReady }
        assertEquals(newReady, repo().lookup(track))
        assertEquals(1, calls)
    }

    @Test fun freshNoMatchSkipsTheServer() = runTest {
        store.save(key, TriviaResult.NoMatch, now - 12 * 60 * 60 * 1000L)
        assertEquals(TriviaResult.NoMatch, repo().lookup(track))
        assertEquals(0, calls)
        store.save(key, TriviaResult.NoMatch, now - 8 * day)
        next = { TriviaResult.NoMatch }
        assertEquals(TriviaResult.NoMatch, repo().lookup(track))
        assertEquals(1, calls)
    }

    private val reports = mutableListOf<String?>()
    private fun reporting() = TriviaRepository(store, api, { now }, onUnreachable = { reports += it })

    @Test fun unreachableWithNothingSavedIsReported() = runTest {
        next = { throw IOException("offline") }
        reporting().lookup(track)
        assertEquals(listOf<String?>(key), reports)
    }

    @Test fun serverErrorWithNothingSavedIsReported() = runTest {
        next = { TriviaResult.Error("HTTP 401") }
        reporting().lookup(track)
        assertEquals(listOf<String?>(key), reports)
    }

    @Test fun fallbackClearsTheReport() = runTest {
        store.save(key, oldReady, now - 40 * day)
        next = { throw IOException("offline") }
        reporting().lookup(track)
        assertEquals(listOf<String?>(null), reports)
    }

    @Test fun freshReplyClearsTheReport() = runTest {
        next = { newReady }
        reporting().lookup(track)
        assertEquals(listOf<String?>(null), reports)
    }

    @Test fun offlineWithNoCacheReturnsNullAndStoresNothing() = runTest {
        next = { throw IOException("offline") }
        assertNull(repo().lookup(track))
        assertNull(store.cached(key))
    }

    @Test fun offlineWithCacheReturnsTheCachedAnswer() = runTest {
        store.save(key, oldReady, now - 40 * day)
        next = { throw IOException("offline") }
        assertEquals(oldReady, repo().lookup(track))
        assertEquals(now, store.cached(key)!!.lastPlayedAt)
    }

    @Test fun serverErrorDoesNotOverwriteAGoodAnswer() = runTest {
        store.save(key, oldReady, now - 40 * day)
        next = { TriviaResult.Error("internal") }
        assertEquals(oldReady, repo().lookup(track))
        assertEquals(oldReady, store.cached(key)!!.result)
        assertEquals(now - 40 * day, store.cached(key)!!.fetchedAt)
    }

    @Test fun staleReadyIsKeptWhenServerSaysAiUnavailable() = runTest {
        store.save(key, oldReady, now - 40 * day)
        next = { aiDown }
        assertEquals(oldReady, repo().lookup(track))
        assertEquals(oldReady, store.cached(key)!!.result)
        assertEquals(now - 40 * day, store.cached(key)!!.fetchedAt) // still stale: next play asks again
        assertEquals(now, store.cached(key)!!.lastPlayedAt)
    }

    @Test fun staleReadyIsKeptWhenServerSaysNoMatch() = runTest {
        store.save(key, oldReady, now - 40 * day)
        next = { TriviaResult.NoMatch }
        assertEquals(oldReady, repo().lookup(track))
        assertEquals(oldReady, store.cached(key)!!.result)
        assertTrue(store.cached(key)!!.result is TriviaResult.Ready)
    }

    @Test fun degradedNoMatchIsRetriedSoon() = runTest {
        // The server answers no_match without caching it when MusicBrainz is down; don't block the song for a week.
        store.save(key, TriviaResult.NoMatch, now - 2 * day)
        next = { newReady }
        assertEquals(newReady, repo().lookup(track))
        assertEquals(1, calls)
    }

    @Test fun thinReadyIsRefreshedWithinAWeek() = runTest {
        store.save(key, oldReady, now - 8 * day)
        next = { newReady }
        assertEquals(newReady, repo().lookup(track))
        assertEquals(1, calls)
    }

    @Test fun notConfiguredUsesCacheOnly() = runTest {
        assertNull(repo(api = null).lookup(track))
        store.save(key, oldReady, now - 40 * day)
        assertEquals(oldReady, repo(api = null).lookup(track))
    }
}
