package com.songtrivia.ui.cover

import android.graphics.Bitmap
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtStoreTest {
    private val dir: File = Files.createTempDirectory("art").toFile()
    private val store = ArtStore(dir)

    @Test fun scaledSizeCapsLongestSide() {
        assertEquals(512 to 256, scaledSize(3000, 1500))
        assertEquals(256 to 512, scaledSize(1500, 3000))
    }

    @Test fun scaledSizeNeverUpscales() = assertEquals(300 to 300, scaledSize(300, 300))

    @Test fun scaledSizeIsAtLeastOnePixel() = assertEquals(512 to 1, scaledSize(5000, 1))

    @Test fun fileNameIsStableAndHidesTheKey() {
        val f = store.fileFor("indian ocean|kandisa")
        assertEquals(f, store.fileFor("indian ocean|kandisa"))
        assertTrue(f.name, Regex("[0-9a-f]{40}\\.jpg").matches(f.name))
        assertNotEquals(f, store.fileFor("queen|bohemian rhapsody"))
    }

    @Test fun saveThenLoadRoundTrips() {
        store.save("k", Bitmap.createBitmap(2000, 1000, Bitmap.Config.ARGB_8888))
        val back = store.load("k")!!
        assertEquals(512, back.width)
        assertEquals(256, back.height)
    }

    @Test fun missingOrCorruptLoadsNull() {
        assertNull(store.load("nothing"))
        store.fileFor("junk").writeText("junk")
        assertNull(store.load("junk"))
    }
}
