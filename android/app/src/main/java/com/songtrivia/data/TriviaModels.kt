package com.songtrivia.data

/** What a fact is about. Facts are always ordered song, album, artist. */
enum class About { SONG, ALBUM, ARTIST }

data class SourceRef(val name: String, val url: String)

/** A fact in the AI's own words. [source] is null for unverified facts (the AI's own knowledge). */
data class Fact(val text: String, val about: About, val source: SourceRef?)

/** A short sentence quoted word for word from Wikipedia, shown when the AI couldn't run. */
data class Quote(val text: String, val source: SourceRef)

data class SongMeta(val title: String, val artist: String, val album: String?, val year: Int?)

/** The server's answer for one song. */
sealed interface TriviaResult {
    /** [short] goes in the notification; [deep] is the longer read, flattened song, album, artist. */
    data class Ready(
        val song: SongMeta,
        val short: List<Fact>,
        val deep: List<Fact>,
        val unverified: List<Fact>,
    ) : TriviaResult

    data class AiUnavailable(val song: SongMeta, val quote: Quote?) : TriviaResult

    data object NoMatch : TriviaResult

    data class Error(val message: String) : TriviaResult
}
