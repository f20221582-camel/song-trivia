package com.songtrivia.detect

/** A song reported by a music app's media session. Only built when it has both a title and an artist. */
data class TrackInfo(
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val sourcePackage: String,
) {
    /** Identity used to tell tracks apart: lowercased "artist|title". */
    val key: String get() = "${artist.lowercase()}|${title.lowercase()}"

    companion object {
        fun from(
            title: String?,
            artist: String?,
            album: String?,
            durationMs: Long?,
            sourcePackage: String,
            albumArtist: String? = null,
        ): TrackInfo? {
            val t = title?.trim().orEmpty()
            // Some players fill only the album artist.
            val a = artist?.trim()?.takeIf { it.isNotEmpty() } ?: albumArtist?.trim().orEmpty()
            if (t.isEmpty() || a.isEmpty()) return null
            return TrackInfo(
                title = t,
                artist = a,
                album = album?.trim()?.takeIf { it.isNotEmpty() },
                durationMs = durationMs?.takeIf { it > 0 },
                sourcePackage = sourcePackage,
            )
        }
    }
}
