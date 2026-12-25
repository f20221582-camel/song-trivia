package com.songtrivia.ui.cover

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

/** The size a cover is saved at: aspect ratio kept, longest side at most [max], never upscaled, at least 1×1. */
fun scaledSize(width: Int, height: Int, max: Int = 512): Pair<Int, Int> {
    val longest = max(width, height)
    if (longest <= max) return max(width, 1) to max(height, 1)
    val scale = max.toDouble() / longest
    return max((width * scale).roundToInt(), 1) to max((height * scale).roundToInt(), 1)
}

/**
 * One small JPEG per song, so the song page and the notification can show the cover after the
 * music stops. File names are a hash of the song key, so the folder doesn't list what was played.
 * Blocking file work: call [save] and [load] off the main thread.
 */
class ArtStore(private val dir: File) {

    fun fileFor(key: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.jpg")
    }

    fun save(key: String, bitmap: Bitmap) {
        dir.mkdirs()
        val (w, h) = scaledSize(bitmap.width, bitmap.height)
        val small = if (w == bitmap.width && h == bitmap.height) bitmap else Bitmap.createScaledBitmap(bitmap, w, h, true)
        val target = fileFor(key)
        val temp = File(dir, target.name + ".tmp")
        temp.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (!temp.renameTo(target)) temp.delete()
    }

    fun load(key: String): Bitmap? {
        val f = fileFor(key)
        if (!f.isFile) return null
        return try {
            BitmapFactory.decodeFile(f.path)
        } catch (e: Exception) {
            null
        }
    }
}
