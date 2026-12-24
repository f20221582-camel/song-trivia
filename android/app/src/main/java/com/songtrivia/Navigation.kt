package com.songtrivia

/** The app's screens. The two tabs are Now playing and History; a song page opens from either, or from the notification. */
sealed interface Screen {
    data object NowPlaying : Screen
    data object History : Screen
    data class Song(val key: String) : Screen
}

/** Where a launch or notification tap lands: the song it names, else Now playing. */
fun screenForIntent(songKey: String?): Screen =
    if (songKey.isNullOrBlank()) Screen.NowPlaying else Screen.Song(songKey)

/** A plain string, so the current screen survives rotation and process restarts. */
fun Screen.toRoute(): String = when (this) {
    Screen.NowPlaying -> "now"
    Screen.History -> "history"
    is Screen.Song -> "song:$key"
}

fun screenFromRoute(route: String): Screen = when {
    route == "history" -> Screen.History
    route.startsWith("song:") -> Screen.Song(route.removePrefix("song:"))
    else -> Screen.NowPlaying
}
