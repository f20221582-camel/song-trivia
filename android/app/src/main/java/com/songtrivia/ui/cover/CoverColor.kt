package com.songtrivia.ui.cover

import android.graphics.Bitmap
import androidx.palette.graphics.Palette
import com.songtrivia.ui.theme.contrastRatio

/** The Palette swatches the cover colour is chosen from, as opaque ARGB ints (null = not found). */
data class CoverSwatches(val darkVibrant: Int?, val vibrant: Int?, val darkMuted: Int?, val dominant: Int?)

/** Eight muted tones for songs with no cover; each keeps white text readable (≥ 4.5:1). */
val FALLBACK_TONES: List<Int> = listOf(
    0xFF7A3E1D, 0xFF1F4E79, 0xFF2F6B4F, 0xFF6B2D5C, 0xFF5A4A1E, 0xFF3B3F8C, 0xFF7A2E2E, 0xFF2E5E66,
).map { it.toInt() }

private const val WHITE = 0xFFFFFFFF.toInt()
private const val MIN_CONTRAST = 4.5

/**
 * The colour behind a song's header and notification: the cover's dark vibrant swatch, else vibrant,
 * dark muted, dominant, darkened until white text on it is readable. No cover: a fixed tone for [key].
 */
fun coverColor(swatches: CoverSwatches?, key: String): Int {
    val pick = swatches?.run { darkVibrant ?: vibrant ?: darkMuted ?: dominant } ?: return fallbackColor(key)
    return readableUnderWhite(pick)
}

/** Darkens [color] in 10% steps until white text on it reaches 4.5:1. */
fun readableUnderWhite(color: Int): Int {
    var r = (color shr 16) and 0xFF
    var g = (color shr 8) and 0xFF
    var b = color and 0xFF
    var c = opaque(r, g, b)
    while (contrastRatio(WHITE, c) < MIN_CONTRAST) {
        r = (r * 0.9).toInt(); g = (g * 0.9).toInt(); b = (b * 0.9).toInt()
        c = opaque(r, g, b)
    }
    return c
}

fun fallbackColor(key: String): Int = FALLBACK_TONES[Math.floorMod(key.hashCode(), FALLBACK_TONES.size)]

/**
 * Palette glue: reads the four swatches from a cover, or null when its pixels can't be read (a recycled
 * bitmap; a hardware bitmap that won't copy), so the caller falls back to the song's fixed tone.
 */
fun swatchesOf(bitmap: Bitmap): CoverSwatches? = runCatching {
    // Palette reads pixels, which a hardware bitmap doesn't allow: work on a software copy.
    val readable = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    val p = Palette.from(readable).generate()
    CoverSwatches(p.darkVibrantSwatch?.rgb, p.vibrantSwatch?.rgb, p.darkMutedSwatch?.rgb, p.dominantSwatch?.rgb)
}.getOrNull()

private fun opaque(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
