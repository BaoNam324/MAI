package com.mai.agent.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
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

    /**
     * Giữ tối đa [keep] dòng mới nhất (LRU theo thời điểm ghi), xóa phần cũ còn lại.
     * `NOT IN (SELECT … LIMIT n)` được SQLite hỗ trợ trực tiếp trên API 26+.
     */
    @Query(
        "DELETE FROM action_cache WHERE commandKey NOT IN (" +
            "SELECT commandKey FROM action_cache ORDER BY updatedAtEpochMs DESC LIMIT :keep" +
            ")",
    )
    suspend fun trimOldest(keep: Int)

    @Query("DELETE FROM action_cache")
    suspend fun clearAll()
}

@Database(
    entities = [ActionCacheEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class MaiDatabase : RoomDatabase() {
    abstract fun actionCacheDao(): ActionCacheDao

    companion object {
        private const val DB_NAME = "mai_action_cache.db"

        @Volatile
        private var INSTANCE: MaiDatabase? = null

        /**
         * Thread-safe singleton: 1 file .db duy nhất trên thiết bị, khởi tạo lười biếng.
         * (Database chỉ chứa cache tái tạo được nên nâng cấp schema sẽ tạo lại bảng,
         * không cần Migration thủ công.)
         */
        fun get(context: Context): MaiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MaiDatabase::class.java,
                    DB_NAME,
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
