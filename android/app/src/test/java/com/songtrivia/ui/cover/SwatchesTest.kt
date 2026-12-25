package com.songtrivia.ui.cover

import android.graphics.Bitmap
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwatchesTest {
    @Test fun readableCoverGivesSwatches() =
        assertNotNull(swatchesOf(Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFC82828.toInt()) }))

    // A picture whose pixels can't be read (recycled, or a hardware bitmap) must fall back, not crash.
    @Test fun unreadableCoverGivesNoSwatches() {
        val gone = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { recycle() }
        assertNull(swatchesOf(gone))
    }
}
