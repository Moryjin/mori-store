package com.moryjin.moristore.core.database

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

@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val url: String,
    val displayName: String,
    val enabled: Boolean,
    val etag: String,
    val lastSyncedAtMs: Long,
    val lastError: String,
    val resolvedPackageName: String,
)

@Entity(tableName = "cached_apps")
data class CachedAppEntity(
    @PrimaryKey val compositeKey: String,
    val sourceId: String,
    val appId: String,
    val packageName: String,
    val trustTier: String,
    val payloadJson: String,
    val updatedAtMs: Long,
)

@Dao
interface MoriSourceDao {
    @Query("SELECT * FROM sources ORDER BY CASE WHEN kind = 'OFFICIAL' THEN 0 ELSE 1 END, displayName ASC")
    fun observeAll(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources")
    suspend fun getAll(): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SourceEntity)

    @Query("DELETE FROM sources WHERE id = :id AND kind != 'OFFICIAL'")
    suspend fun deleteNonOfficial(id: String)

    @Query("UPDATE sources SET enabled = :enabled WHERE id = :id AND kind != 'OFFICIAL'")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE sources SET resolvedPackageName = :pkg WHERE id = :id")
    suspend fun setResolvedPackageName(id: String, pkg: String)
}

@Dao
interface MoriCachedAppDao {
    @Query("SELECT * FROM cached_apps ORDER BY CASE WHEN trustTier = 'OFFICIAL_MORYJIN' THEN 0 WHEN trustTier = 'COMMUNITY_VERIFIED' THEN 1 ELSE 2 END, updatedAtMs DESC")
    fun observeAll(): Flow<List<CachedAppEntity>>

    @Query("SELECT * FROM cached_apps WHERE sourceId = :sourceId")
    suspend fun getBySource(sourceId: String): List<CachedAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CachedAppEntity>)

    @Query("DELETE FROM cached_apps WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: String)

    @Query("DELETE FROM cached_apps WHERE sourceId = :sourceId AND updatedAtMs < :minUpdatedAt")
    suspend fun deleteStaleForSource(sourceId: String, minUpdatedAt: Long)
}

@Database(
    entities = [
        SourceEntity::class,
        CachedAppEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class MoriStoreDatabase : RoomDatabase() {
    abstract fun sourceDao(): MoriSourceDao
    abstract fun cachedAppDao(): MoriCachedAppDao

    companion object {
        @Volatile
        private var instance: MoriStoreDatabase? = null

        fun getInstance(context: Context): MoriStoreDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MoriStoreDatabase::class.java,
                    "mori_store_v1.db",
                ).build().also { instance = it }
            }
    }
}
