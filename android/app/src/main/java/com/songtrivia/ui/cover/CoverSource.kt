package com.songtrivia.ui.cover

import android.graphics.Bitmap

/**
 * A song's cover: the player's live picture while that song is the one playing, else the saved copy.
 * [live] gives the playing song's key and picture; [saved] reads the stored copy (disk: call off the main thread when you can).
 */
class CoverSource(
    private val live: () -> Pair<String?, Bitmap?>,
    private val saved: (String) -> Bitmap?,
) {
    fun cover(key: String): Bitmap? {
        val (liveKey, liveArt) = live()
        return if (liveKey == key && liveArt != null) liveArt else saved(key)
    }
}
