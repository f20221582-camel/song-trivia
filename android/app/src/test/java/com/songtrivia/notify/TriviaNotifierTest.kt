package com.songtrivia.notify

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.songtrivia.data.About
import com.songtrivia.data.Fact
import com.songtrivia.data.SongMeta
import com.songtrivia.data.SourceRef
import com.songtrivia.ui.cover.CoverSource
import com.songtrivia.ui.cover.coverColor
import com.songtrivia.ui.cover.fallbackColor
import com.songtrivia.ui.cover.swatchesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TriviaNotifierTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val key = "indian ocean|kandisa"
    private val song = SongMeta("Kandisa", "Indian Ocean", "Kandisa", 2000)
    private val facts = listOf(Fact("A fact.", About.SONG, SourceRef("Wikipedia", "https://en.wikipedia.org/wiki/K")))
    private val cover = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 40, 40)) }

    @Before fun grant() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun posted() = shadowOf(app.getSystemService(NotificationManager::class.java))
        .getNotification(TriviaNotifier.NOTIFICATION_ID)

    @Test fun cardCarriesCoverAndColour() {
        val n = TriviaNotifier(app, CoverSource({ key to cover }, { null })).apply { ensureChannel() }
        n.showFact(key, song, listOf("song|a fact."), facts, 0)
        val notification = posted()
        assertNotNull(notification.getLargeIcon())
        assertEquals(coverColor(swatchesOf(cover), key), notification.color)
    }

    @Test fun statusBarShowsTheTriviaGlyph() {
        val n = TriviaNotifier(app, CoverSource({ null to null }, { null })).apply { ensureChannel() }
        n.showFact(key, song, listOf("song|a fact."), facts, 0)
        assertEquals(com.songtrivia.R.drawable.ic_stat_trivia, posted().smallIcon.resId)
    }

    @Test fun noCoverMeansNoLargeIcon() {
        val n = TriviaNotifier(app, CoverSource({ null to null }, { null })).apply { ensureChannel() }
        n.showFact(key, song, listOf("song|a fact."), facts, 0)
        val notification = posted()
        assertNull(notification.getLargeIcon())
        assertEquals(fallbackColor(key), notification.color)
    }
}
