package com.songtrivia

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.songtrivia.data.Fact
import com.songtrivia.data.SongMeta
import com.songtrivia.notify.Card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PauseControlTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val settings = AppSettings(app)
    private var clears = 0
    private val card = object : Card {
        override fun show(songKey: String, song: SongMeta, factIds: List<String>, facts: List<Fact>, index: Int) = Unit
        override fun clear() { clears++ }
    }

    @Test fun pausingClearsTheCardWithoutTheListener() {
        PauseControl(settings, card).setPaused(true)
        assertEquals(1, clears)
        assertTrue(settings.paused.value)
    }

    @Test fun unpausingDoesNotClear() {
        PauseControl(settings, card).setPaused(false)
        assertEquals(0, clears)
        assertFalse(settings.paused.value)
    }
}
