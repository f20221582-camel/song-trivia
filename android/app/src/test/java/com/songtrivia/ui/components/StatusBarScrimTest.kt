package com.songtrivia.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusBarScrimTest {
    @Test fun clearAtTheTop() = assertEquals(0f, scrimAlpha(0, 200f), 0f)
    @Test fun halfwayThroughTheFade() = assertEquals(0.5f, scrimAlpha(100, 200f), 0.001f)
    @Test fun solidOnceScrolledPastTheFade() = assertEquals(1f, scrimAlpha(5000, 200f), 0f)
}
