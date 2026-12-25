package com.songtrivia.detect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class CoverCacheTest {
    private var loads = 0
    private fun load(): Any = Any().also { loads++ }

    @Test fun playbackUpdatesReuseTheSameCover() {
        val cache = CoverCache<String, Any>()
        val first = cache.get("s", refresh = false, load = ::load)
        repeat(5) { assertSame(first, cache.get("s", refresh = false, load = ::load)) }
        assertEquals(1, loads)
    }

    @Test fun metadataChangeReloads() {
        val cache = CoverCache<String, Any>()
        val first = cache.get("s", refresh = false, load = ::load)
        val second = cache.get("s", refresh = true, load = ::load)
        assert(first !== second)
        assertEquals(2, loads)
    }

    @Test fun forgottenSessionReloads() {
        val cache = CoverCache<String, Any>()
        cache.get("s", refresh = false, load = ::load)
        cache.forget("s")
        cache.get("s", refresh = false, load = ::load)
        assertEquals(2, loads)
    }

    @Test fun noPictureIsRememberedToo() {
        val cache = CoverCache<String, Any>()
        var calls = 0
        repeat(3) { cache.get("s", refresh = false) { calls++; null } }
        assertEquals(1, calls)
    }
}
