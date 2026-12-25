package com.songtrivia.ui.theme

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    @Test fun blackOnWhiteIs21() =
        assertEquals(21.0, contrastRatio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)

    @Test fun sameColourIs1() = assertEquals(1.0, contrastRatio(0xFF7A3E1D.toInt(), 0xFF7A3E1D.toInt()), 0.0001)

    @Test fun tokensAreReadable() {
        assertTrue(contrastRatio(TextPrimary.toArgb(), Background.toArgb()) >= 7)
        assertTrue(contrastRatio(TextSecondary.toArgb(), Card.toArgb()) >= 4.5)
        assertTrue(contrastRatio(TextHint.toArgb(), Background.toArgb()) >= 4.5)
        assertTrue(contrastRatio(OnAccent.toArgb(), Accent.toArgb()) >= 4.5)
    }
}
