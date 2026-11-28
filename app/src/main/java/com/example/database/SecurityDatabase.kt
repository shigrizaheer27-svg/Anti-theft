package com.example.database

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_security_events")
data class LocalSecurityEventEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val eventType: String,
    val severity: String,
    val title: String,
    val details: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val syncedToCloud: Boolean = false
)

@Entity(tableName = "local_location_cache")
data class LocalLocationCacheEntity(
    @PrimaryKey val id: Int = 1,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val providerName: String,
    val updatedAtMillis: Long,
    val isOfflineSnapshot: Boolean = false
)

@Dao
interface LocalSecurityDao {
    @Query("SELECT * FROM local_security_events ORDER BY timestampMillis DESC LIMIT 100")
    fun observeEvents(): Flow<List<LocalSecurityEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: LocalSecurityEventEntity): Long

    @Query("DELETE FROM local_security_events")
    suspend fun clearEvents()

    @Query("SELECT * FROM local_location_cache WHERE id = 1")
    fun observeLastKnownLocation(): Flow<LocalLocationCacheEntity?>

    @Query("SELECT * FROM local_location_cache WHERE id = 1")
    suspend fun getLastKnownLocation(): LocalLocationCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocation(location: LocalLocationCacheEntity)

    @Query("DELETE FROM local_location_cache")
    suspend fun clearCachedLocation()
}

@Database(
    entities = [LocalSecurityEventEntity::class, LocalLocationCacheEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SecurityDatabase : RoomDatabase() {
    abstract fun localSecurityDao(): LocalSecurityDao

    companion object {
        @Volatile
        private var instance: SecurityDatabase? = null

        fun getInstance(context: Context): SecurityDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SecurityDatabase::class.java,
                    "antitheft_guard_local.db"
                ).build().also { instance = it }
            }
        }
    }
}
