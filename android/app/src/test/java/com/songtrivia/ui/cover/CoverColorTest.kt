package com.songtrivia.ui.cover

import com.songtrivia.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverColorTest {
    private val white = 0xFFFFFFFF.toInt()
    private val darkVibrant = 0xFF1F4E79.toInt()
    private val vibrant = 0xFF3B7FCC.toInt()
    private val darkMuted = 0xFF2E3B44.toInt()
    private val dominant = 0xFF6B2D5C.toInt()

    @Test fun prefersDarkVibrant() =
        assertEquals(darkVibrant, coverColor(CoverSwatches(darkVibrant, vibrant, darkMuted, dominant), "a|b"))

    @Test fun fallsBackInOrder() {
        assertEquals(readableUnderWhite(dominant), coverColor(CoverSwatches(null, null, null, dominant), "a|b"))
        assertEquals(readableUnderWhite(vibrant), coverColor(CoverSwatches(null, vibrant, darkMuted, dominant), "a|b"))
        assertEquals(darkMuted, coverColor(CoverSwatches(null, null, darkMuted, dominant), "a|b"))
    }

    @Test fun lightCoverIsDarkenedUntilReadable() {
        val yellow = 0xFFFFFF00.toInt()
        val c = coverColor(CoverSwatches(null, yellow, null, null), "a|b")
        assertTrue(contrastRatio(white, c) >= 4.5)
        assertNotEquals(yellow, c)
        assertEquals(0xFF, c ushr 24)
    }

    @Test fun whiteCoverIsDarkenedToo() =
        assertTrue(contrastRatio(white, coverColor(CoverSwatches(null, null, null, white), "a|b")) >= 4.5)

    @Test fun noCoverUsesAToneFromTheKey() {
        val c = coverColor(null, "a|b")
        assertEquals(c, coverColor(null, "a|b"))
        assertTrue(c in FALLBACK_TONES)
        assertEquals(c, coverColor(CoverSwatches(null, null, null, null), "a|b"))
        assertEquals(c, fallbackColor("a|b"))
    }

    @Test fun everyFallbackToneIsReadable() {
        assertEquals(8, FALLBACK_TONES.size)
        for (t in FALLBACK_TONES) assertTrue(contrastRatio(white, t) >= 4.5)
    }
}
