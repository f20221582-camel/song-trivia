package com.songtrivia.data

import com.songtrivia.data.db.FactRow
import com.songtrivia.data.db.ShownRow
import com.songtrivia.data.db.SongRow
import com.songtrivia.data.db.TriviaDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** A song's stored answer. */
data class CachedSong(val key: String, val result: TriviaResult, val fetchedAt: Long, val lastPlayedAt: Long)

/** The phone's copy of every answer, plus which facts were shown when. Serves History and offline plays. */
class SongStore(private val dao: TriviaDao) {

    /** Replaces everything stored for [key]. [TriviaResult.Error] is never stored. */
    suspend fun save(key: String, result: TriviaResult, nowMs: Long) {
        val (row, facts) = when (result) {
            is TriviaResult.Ready -> songRow(key, result.song, STATUS_READY, null, nowMs) to
                rows(key, "short", result.short) + rows(key, "deep", result.deep) + rows(key, "unverified", result.unverified)
            is TriviaResult.AiUnavailable -> songRow(key, result.song, STATUS_AI_UNAVAILABLE, result.quote, nowMs) to emptyList()
            TriviaResult.NoMatch -> songRow(key, SongMeta("", "", null, null), STATUS_NO_MATCH, null, nowMs) to emptyList()
            is TriviaResult.Error -> return
        }
        dao.replaceSong(row, facts)
    }

    suspend fun cached(key: String): CachedSong? = dao.song(key)?.let { toCached(it, dao.facts(key)) }

    suspend fun touch(key: String, nowMs: Long) = dao.touch(key, nowMs)

    fun song(key: String): Flow<CachedSong?> =
        combine(dao.songFlow(key), dao.factsFlow(key)) { row, facts -> row?.let { toCached(it, facts) } }

    /** Songs with something to show (not no_match), most recently played first. */
    fun history(): Flow<List<SongRow>> = dao.history()

    suspend fun lastShown(factIds: List<String>): Map<String, Long> =
        if (factIds.isEmpty()) emptyMap() else dao.shown(factIds).associate { it.factId to it.lastShownAt }

    suspend fun markShown(factId: String, nowMs: Long) = dao.upsertShown(ShownRow(factId, nowMs))

    private fun songRow(key: String, s: SongMeta, status: String, quote: Quote?, nowMs: Long) = SongRow(
        key = key, title = s.title, artist = s.artist, album = s.album, year = s.year, status = status,
        quoteText = quote?.text, quoteName = quote?.source?.name, quoteUrl = quote?.source?.url,
        fetchedAt = nowMs, lastPlayedAt = nowMs,
    )

    private fun rows(key: String, kind: String, facts: List<Fact>) = facts.mapIndexed { i, f ->
        FactRow(songKey = key, kind = kind, about = f.about.name, text = f.text,
            sourceName = f.source?.name, sourceUrl = f.source?.url, position = i)
    }

    private fun toCached(row: SongRow, facts: List<FactRow>): CachedSong {
        val song = SongMeta(row.title, row.artist, row.album, row.year)
        fun of(kind: String) = facts.filter { it.kind == kind }.sortedBy { it.position }.map { f ->
            val src = if (f.sourceName != null && f.sourceUrl != null) SourceRef(f.sourceName, f.sourceUrl) else null
            Fact(f.text, About.valueOf(f.about), src)
        }
        val result = when (row.status) {
            STATUS_READY -> TriviaResult.Ready(song, of("short"), of("deep"), of("unverified"))
            STATUS_AI_UNAVAILABLE -> TriviaResult.AiUnavailable(song,
                if (row.quoteText != null && row.quoteName != null && row.quoteUrl != null)
                    Quote(row.quoteText, SourceRef(row.quoteName, row.quoteUrl)) else null)
            else -> TriviaResult.NoMatch
        }
        return CachedSong(row.key, result, row.fetchedAt, row.lastPlayedAt)
    }

    companion object {
        const val STATUS_READY = "ready"
        const val STATUS_AI_UNAVAILABLE = "ai_unavailable"
        const val STATUS_NO_MATCH = "no_match"
    }
}
