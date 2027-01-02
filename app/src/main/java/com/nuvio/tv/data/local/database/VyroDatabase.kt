package com.nuvio.tv.data.local.database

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
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** One answer of a metadata source. Never put a key or an addon address in [key] or [json]. */
@Entity(tableName = "metadata_cache")
data class CachedMetadata(@PrimaryKey val key: String, val json: String, val fetchedAtMs: Long)

@Dao
interface MetadataCacheDao {
    @Query("SELECT * FROM metadata_cache WHERE `key` = :key")
    suspend fun get(key: String): CachedMetadata?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entry: CachedMetadata)

    @Query("DELETE FROM metadata_cache WHERE fetchedAtMs < :timeMs")
    suspend fun deleteFetchedBefore(timeMs: Long)
}

/** Schemas are exported to `app/schemas`. Every new version needs a migration: later tables hold watch history. */
@Database(entities = [CachedMetadata::class], version = 1)
abstract class VyroDatabase : RoomDatabase() {
    abstract fun metadataCache(): MetadataCacheDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): VyroDatabase =
        Room.databaseBuilder(context, VyroDatabase::class.java, "vyro.db").build()

    @Provides
    fun provideMetadataCacheDao(database: VyroDatabase): MetadataCacheDao = database.metadataCache()
}
