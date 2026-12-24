package com.songtrivia.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.songtrivia.data.db.TriviaDatabase

val wiki = SourceRef("Wikipedia", "https://en.wikipedia.org/wiki/Kandisa")
val kandisa = SongMeta("Kandisa", "Indian Ocean", "Kandisa", 2000)
val songFact = Fact("An ancient prayer", About.SONG, wiki)
val albumFact = Fact("Cult status", About.ALBUM, wiki)
val artistFact = Fact("Sold a guitar", About.ARTIST, SourceRef("MusicBrainz", "https://musicbrainz.org/artist/a1"))

fun readyWith(short: List<Fact> = listOf(songFact, artistFact)) = TriviaResult.Ready(
    song = kandisa,
    short = short,
    deep = listOf(Fact("Deep song", About.SONG, wiki), Fact("Deep album", About.ALBUM, wiki), Fact("Deep artist", About.ARTIST, wiki)),
    unverified = listOf(Fact("Maybe", About.ALBUM, null)),
)

/** An in-memory database for Robolectric tests. */
fun memoryDb(): TriviaDatabase = Room.inMemoryDatabaseBuilder(
    ApplicationProvider.getApplicationContext<Context>(), TriviaDatabase::class.java,
).allowMainThreadQueries().build()
