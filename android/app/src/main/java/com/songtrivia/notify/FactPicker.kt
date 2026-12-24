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
        val fresh = short.filter { f ->
            f.about == About.SONG || lastShown[factId(f)]?.let { nowMs - it >= REPEAT_WINDOW_MS } ?: true
        }
        if (fresh.isNotEmpty() || short.isEmpty()) return fresh
        return listOf(short.minBy { lastShown[factId(it)] ?: Long.MIN_VALUE })
    }
}
