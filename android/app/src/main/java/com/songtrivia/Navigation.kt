package com.songtrivia

/** The app's screens: Now playing, and a song page opened from it or from the notification. */
sealed interface Screen {
    data object NowPlaying : Screen
    data class Song(val key: String) : Screen
}

/** Where a launch or notification tap lands: the song it names, else Now playing. */
fun screenForIntent(songKey: String?): Screen =
    if (songKey.isNullOrBlank()) Screen.NowPlaying else Screen.Song(songKey)

/** A plain string, so the current screen survives rotation and process restarts. */
fun Screen.toRoute(): String = when (this) {
    Screen.NowPlaying -> "now"
    is Screen.Song -> "song:$key"
}

fun screenFromRoute(route: String): Screen = when {
    route.startsWith("song:") -> Screen.Song(route.removePrefix("song:"))
    else -> Screen.NowPlaying
}
