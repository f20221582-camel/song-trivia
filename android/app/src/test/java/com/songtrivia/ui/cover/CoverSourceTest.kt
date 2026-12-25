package com.songtrivia.ui.cover

import android.graphics.Bitmap
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoverSourceTest {
    private val live = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    private val saved = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

    @Test fun liveWinsForTheSameSong() =
        assertSame(live, CoverSource({ "a|b" to live }, { saved }).cover("a|b"))

    @Test fun otherSongUsesSaved() =
        assertSame(saved, CoverSource({ "x|y" to live }, { saved }).cover("a|b"))

    @Test fun noLivePictureUsesSaved() =
        assertSame(saved, CoverSource({ "a|b" to null }, { saved }).cover("a|b"))

    @Test fun nothingAnywhereIsNull() =
        assertNull(CoverSource({ null to null }, { null }).cover("a|b"))
}
