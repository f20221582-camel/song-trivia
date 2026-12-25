package com.songtrivia.detect

import android.graphics.Bitmap
import android.media.MediaMetadata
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
class CoverArtTest {
    private fun bmp() = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    private fun meta(album: Bitmap?, art: Bitmap?, icon: Bitmap?): MediaMetadata = MediaMetadata.Builder().apply {
        album?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) }
        art?.let { putBitmap(MediaMetadata.METADATA_KEY_ART, it) }
        icon?.let { putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, it) }
    }.build()

    @Test fun prefersAlbumArtThenArtThenDisplayIcon() {
        val a = bmp(); val b = bmp(); val c = bmp()
        assertSame(a, coverOf(meta(a, b, c)))
        assertSame(b, coverOf(meta(null, b, c)))
        assertSame(c, coverOf(meta(null, null, c)))
    }

    @Test fun noPictureIsNull() = assertNull(coverOf(meta(null, null, null)))
}
