package com.songtrivia.data

import com.songtrivia.detect.TrackInfo
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Converts between the server's JSON (see server/src/types.ts) and [TriviaResult]. */
object TriviaJson {
    fun requestBody(track: TrackInfo): String = JSONObject().apply {
        put("title", track.title)
        put("artist", track.artist)
        track.album?.let { put("album", it) }
        track.durationMs?.let { put("durationMs", it) }
    }.toString()

    fun parse(body: String): TriviaResult = try {
        val o = JSONObject(body)
        when (val status = o.optString("status")) {
            "ready" -> TriviaResult.Ready(
                song = song(o.getJSONObject("song")),
                short = facts(o.optJSONArray("short"), sourced = true),
                deep = o.optJSONObject("deep").let { d ->
                    listOf("song", "album", "artist").flatMap { facts(d?.optJSONArray(it), sourced = true) }
                },
                unverified = facts(o.optJSONArray("unverified"), sourced = false),
            )
            "ai_unavailable" -> TriviaResult.AiUnavailable(
                song = song(o.getJSONObject("song")),
                quote = o.optJSONObject("quote")?.let { q ->
                    val text = str(q, "text")
                    val src = source(q.optJSONObject("source"))
                    if (text != null && src != null) Quote(text, src) else null
                },
            )
            "no_match" -> TriviaResult.NoMatch
            "error" -> TriviaResult.Error(str(o, "message") ?: "error")
            else -> TriviaResult.Error("unknown status $status")
        }
    } catch (e: JSONException) {
        TriviaResult.Error("bad reply")
    }

    private fun song(o: JSONObject) = SongMeta(
        title = o.getString("title"),
        artist = o.getString("artist"),
        album = str(o, "album"),
        year = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
    )

    /** Skips malformed facts instead of failing the whole reply. */
    private fun facts(a: JSONArray?, sourced: Boolean): List<Fact> {
        if (a == null) return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val f = a.optJSONObject(i) ?: return@mapNotNull null
            val text = str(f, "text") ?: return@mapNotNull null
            val about = about(str(f, "about")) ?: return@mapNotNull null
            if (sourced) {
                val src = source(f.optJSONObject("source")) ?: return@mapNotNull null
                Fact(text, about, src)
            } else {
                Fact(text, about, null)
            }
        }
    }

    private fun source(o: JSONObject?): SourceRef? {
        val name = o?.let { str(it, "name") } ?: return null
        val url = str(o, "url") ?: return null
        return SourceRef(name, url)
    }

    private fun about(s: String?): About? = when (s) {
        "song" -> About.SONG
        "album" -> About.ALBUM
        "artist" -> About.ARTIST
        else -> null
    }

    /** A non-blank string, or null when missing, JSON null, or not a string. */
    private fun str(o: JSONObject, key: String): String? =
        if (o.isNull(key)) null else (o.opt(key) as? String)?.takeIf { it.isNotBlank() }
}
