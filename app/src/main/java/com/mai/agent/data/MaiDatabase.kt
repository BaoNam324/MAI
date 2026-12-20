package com.mai.agent.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "action_cache")
data class ActionCacheEntity(
    @PrimaryKey val commandKey: String,
    val screenSignature: String,
    val envelopeJson: String,
    val hitCount: Int = 0,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
)

@Dao
interface ActionCacheDao {
    @Query("SELECT * FROM action_cache WHERE commandKey = :commandKey LIMIT 1")
    suspend fun findByCommand(commandKey: String): ActionCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: ActionCacheEntity)

    @Query("DELETE FROM action_cache WHERE commandKey = :commandKey")
    suspend fun deleteByCommand(commandKey: String)
}

@Database(
    entities = [ActionCacheEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class MaiDatabase : RoomDatabase() {
    abstract fun actionCacheDao(): ActionCacheDao
}
