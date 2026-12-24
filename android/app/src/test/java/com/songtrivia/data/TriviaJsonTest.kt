package com.songtrivia.data

import com.songtrivia.detect.TrackInfo
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TriviaJsonTest {
    private val ready = """{"status":"ready","song":{"title":"Kandisa","artist":"Indian Ocean","album":"Kandisa","year":2000,"mbid":"x"},
      "short":[{"text":"S1","about":"song","source":{"name":"Wikipedia","url":"https://w/1"}}],
      "deep":{"song":[{"text":"D1","about":"song","source":{"name":"Wikipedia","url":"https://w/1"}}],"album":[],
              "artist":[{"text":"D2","about":"artist","source":{"name":"MusicBrainz","url":"https://m/2"}}]},
      "unverified":[{"text":"U1","about":"album"}],"news":[],"generatedAt":"2026-12-24T22:00:00Z"}"""

    @Test fun parsesReady() {
        val r = TriviaJson.parse(ready) as TriviaResult.Ready
        assertEquals(SongMeta("Kandisa", "Indian Ocean", "Kandisa", 2000), r.song)
        assertEquals(listOf(Fact("S1", About.SONG, SourceRef("Wikipedia", "https://w/1"))), r.short)
        assertEquals(listOf("D1", "D2"), r.deep.map { it.text })
        assertEquals(About.ARTIST, r.deep[1].about)
        assertEquals(listOf(Fact("U1", About.ALBUM, null)), r.unverified)
    }

    @Test fun parsesAiUnavailableWithAndWithoutQuote() {
        val a = TriviaJson.parse(
            """{"status":"ai_unavailable","song":{"title":"T","artist":"A"},
            "quote":{"text":"Q.","source":{"name":"Wikipedia","url":"https://w"}}}""",
        ) as TriviaResult.AiUnavailable
        assertEquals(Quote("Q.", SourceRef("Wikipedia", "https://w")), a.quote)
        assertEquals(SongMeta("T", "A", null, null), a.song)
        val noQuote = TriviaJson.parse("""{"status":"ai_unavailable","song":{"title":"T","artist":"A"},"quote":null}""")
        assertNull((noQuote as TriviaResult.AiUnavailable).quote)
    }

    @Test fun parsesNoMatchAndError() {
        assertEquals(TriviaResult.NoMatch, TriviaJson.parse("""{"status":"no_match"}"""))
        assertEquals(TriviaResult.Error("internal"), TriviaJson.parse("""{"status":"error","message":"internal"}"""))
    }

    @Test fun junkIsAnErrorNotACrash() {
        assertTrue(TriviaJson.parse("<html>") is TriviaResult.Error)
        assertTrue(TriviaJson.parse("""{"status":"later"}""") is TriviaResult.Error)
        // A malformed fact is skipped; the rest survive.
        val r = TriviaJson.parse(ready.replace("""[{"text":"S1"""", """[{"about":"song"},{"text":"S1"""")) as TriviaResult.Ready
        assertEquals(1, r.short.size)
    }

    @Test fun requestBodyOmitsMissingFields() {
        val t = TrackInfo.from("Kandisa", "Indian Ocean", null, null, "pkg")!!
        val o = JSONObject(TriviaJson.requestBody(t))
        assertEquals("Kandisa", o.getString("title"))
        assertEquals("Indian Ocean", o.getString("artist"))
        assertFalse(o.has("album"))
        assertFalse(o.has("durationMs"))
        val full = JSONObject(TriviaJson.requestBody(TrackInfo.from("K", "I", "Alb", 412_000, "pkg")!!))
        assertEquals("Alb", full.getString("album"))
        assertEquals(412_000L, full.getLong("durationMs"))
    }
}
