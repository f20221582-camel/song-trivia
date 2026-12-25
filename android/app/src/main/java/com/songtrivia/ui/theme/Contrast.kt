package com.songtrivia.ui.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** WCAG contrast ratio between two opaque ARGB colours: 1.0 (same) to 21.0 (black on white). */
fun contrastRatio(a: Int, b: Int): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** sRGB relative luminance, 0.0 to 1.0. */
private fun luminance(argb: Int): Double {
    fun channel(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}
