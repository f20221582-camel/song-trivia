package com.songtrivia.notify

import com.songtrivia.data.About
import com.songtrivia.data.Fact

/**
 * Chooses which sourced facts the notification cycles through (design §2, "Avoiding repeats").
 * Album and artist facts are shared by every song of that album or artist, so they're skipped
 * if they were shown in the last 7 days. Song facts always lead.
 */
object FactPicker {
    const val REPEAT_WINDOW_MS = 7L * 24 * 60 * 60 * 1000

    fun factId(f: Fact): String = "${f.about.name.lowercase()}|${f.text}"

    fun order(short: List<Fact>, lastShown: Map<String, Long>, nowMs: Long): List<Fact> {
        val sorted = short.sortedBy { it.about.ordinal } // song, album, artist; stable within each
        val fresh = sorted.filter { f ->
            f.about == About.SONG || lastShown[factId(f)]?.let { nowMs - it >= REPEAT_WINDOW_MS } ?: true
        }
        if (fresh.isNotEmpty() || sorted.isEmpty()) return fresh
        return listOf(sorted.minBy { lastShown[factId(it)] ?: Long.MIN_VALUE })
    }
}
