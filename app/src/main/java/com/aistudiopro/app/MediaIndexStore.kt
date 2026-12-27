package com.aistudiopro.app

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

@Entity(tableName = "media_index")
data class MediaIndexEntity(
    @PrimaryKey val uri: String,
    val displayName: String,
    val mediaType: String, // "image" or "video"
    val bucketName: String,
    val labelsText: String, // comma/space separated ML Kit labels
    val dateAddedSec: Long,
    val lastScannedMs: Long
)

@Dao
interface MediaIndexDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MediaIndexEntity>)

    @Query("SELECT * FROM media_index ORDER BY dateAddedSec DESC")
    suspend fun getAll(): List<MediaIndexEntity>

    @Query("SELECT * FROM media_index WHERE mediaType = :type ORDER BY dateAddedSec DESC")
    suspend fun getByType(type: String): List<MediaIndexEntity>

    @Query(
        """
        SELECT * FROM media_index
        WHERE LOWER(displayName) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(bucketName) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(labelsText) LIKE '%' || LOWER(:query) || '%'
        ORDER BY dateAddedSec DESC
        """
    )
    suspend fun search(query: String): List<MediaIndexEntity>

    @Query("DELETE FROM media_index WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM media_index")
    suspend fun clearAll()
}

@Database(
    entities = [MediaIndexEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AiStudioDatabase : RoomDatabase() {
    abstract fun mediaIndexDao(): MediaIndexDao

    companion object {
        @Volatile
        private var instance: AiStudioDatabase? = null

        fun getInstance(context: Context): AiStudioDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AiStudioDatabase::class.java,
                    "ai_studio_pro.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
