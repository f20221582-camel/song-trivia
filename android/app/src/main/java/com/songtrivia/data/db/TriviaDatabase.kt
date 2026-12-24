package com.songtrivia.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** One song the phone has asked about. [status] is ready, ai_unavailable or no_match. */
@Entity(tableName = "songs")
data class SongRow(
    @PrimaryKey val key: String,
    val title: String,
    val artist: String,
    val album: String?,
    val year: Int?,
    val status: String,
    val quoteText: String?,
    val quoteName: String?,
    val quoteUrl: String?,
    val fetchedAt: Long,
    val lastPlayedAt: Long,
)

/** One fact of a song. [kind] is short, deep or unverified; [position] keeps the server's order. */
@Entity(tableName = "facts", indices = [Index("songKey")])
data class FactRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songKey: String,
    val kind: String,
    val about: String,
    val text: String,
    val sourceName: String?,
    val sourceUrl: String?,
    val position: Int,
)

/** When a fact was last shown in the notification (for the 7-day repeat rule). */
@Entity(tableName = "shown")
data class ShownRow(@PrimaryKey val factId: String, val lastShownAt: Long)

@Dao
interface TriviaDao {
    @Transaction
    suspend fun replaceSong(song: SongRow, facts: List<FactRow>) {
        deleteFacts(song.key)
        upsertSong(song)
        insertFacts(facts)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertSong(song: SongRow)
    @Insert suspend fun insertFacts(facts: List<FactRow>)
    @Query("DELETE FROM facts WHERE songKey = :key") suspend fun deleteFacts(key: String)

    @Query("SELECT * FROM songs WHERE `key` = :key") suspend fun song(key: String): SongRow?
    @Query("SELECT * FROM facts WHERE songKey = :key ORDER BY position") suspend fun facts(key: String): List<FactRow>
    @Query("SELECT * FROM songs WHERE `key` = :key") fun songFlow(key: String): Flow<SongRow?>
    @Query("SELECT * FROM facts WHERE songKey = :key ORDER BY position") fun factsFlow(key: String): Flow<List<FactRow>>

    @Query("UPDATE songs SET lastPlayedAt = :nowMs WHERE `key` = :key") suspend fun touch(key: String, nowMs: Long)

    @Query("SELECT * FROM songs WHERE status != 'no_match' ORDER BY lastPlayedAt DESC")
    fun history(): Flow<List<SongRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertShown(row: ShownRow)
    @Query("SELECT * FROM shown WHERE factId IN (:ids)") suspend fun shown(ids: List<String>): List<ShownRow>
}

@Database(entities = [SongRow::class, FactRow::class, ShownRow::class], version = 1, exportSchema = false)
abstract class TriviaDatabase : RoomDatabase() {
    abstract fun dao(): TriviaDao

    companion object {
        @Volatile private var instance: TriviaDatabase? = null

        fun open(context: Context): TriviaDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, TriviaDatabase::class.java, "trivia.db")
                .build().also { instance = it }
        }
    }
}
