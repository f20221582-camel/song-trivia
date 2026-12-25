package com.songtrivia.detect

import android.graphics.Bitmap
import android.media.MediaMetadata

/** The picture a player sends with its track: album art, else general art, else its display icon. */
fun coverOf(metadata: MediaMetadata): Bitmap? =
    metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
        ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
