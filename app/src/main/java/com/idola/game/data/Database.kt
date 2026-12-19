package com.idola.game.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Dernier état récupérable d'une partie hébergée (un enregistrement par salle). */
@Entity(tableName = "saved_games")
data class SavedGameEntity(
    @PrimaryKey val roomCode: String,
    val roomName: String,
    val round: Int,
    val totalRounds: Int,
    val json: String,
    val updatedAt: Long,
)

/** Résultat d'une partie terminée. */
@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roomName: String,
    val finishedAt: Long,
    val rounds: Int,
    val standingsJson: String,
)

@Dao
interface GameDao {
    @Upsert
    suspend fun upsertSave(entity: SavedGameEntity)

    @Query("SELECT * FROM saved_games ORDER BY updatedAt DESC LIMIT 1")
    fun observeLatestSave(): Flow<SavedGameEntity?>

    @Query("SELECT * FROM saved_games ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latestSave(): SavedGameEntity?

    @Query("DELETE FROM saved_games WHERE roomCode = :roomCode")
    suspend fun deleteSave(roomCode: String)

    @Query("DELETE FROM saved_games")
    suspend fun deleteAllSaves()

    @Insert
    suspend fun insertHistory(entity: HistoryEntity)

    @Query("SELECT * FROM history ORDER BY finishedAt DESC")
    fun observeHistory(): Flow<List<HistoryEntity>>

    @Query("DELETE FROM history")
    suspend fun clearHistory()
}

@Database(entities = [SavedGameEntity::class, HistoryEntity::class], version = 1, exportSchema = false)
abstract class IdolaDatabase : RoomDatabase() {
    abstract fun dao(): GameDao
}
