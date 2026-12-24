package com.songtrivia.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TriviaConfigTest {
    @Test fun blankValuesMeanNotConfigured() {
        assertFalse(TriviaConfig("", "k").isConfigured)
        assertFalse(TriviaConfig("https://x", " ").isConfigured)
        assertTrue(TriviaConfig("https://x", "k").isConfigured)
    }

    @Test fun trailingSlashIsDropped() {
        assertEquals("https://x", TriviaConfig("https://x/", "k").url)
    }
}
