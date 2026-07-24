package dev.dillieo.wallpaperbuddy.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WallpaperDao {

    @Query("SELECT * FROM wallpapers ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WallpaperEntity>>

    @Query("SELECT * FROM wallpapers ORDER BY addedAt DESC")
    suspend fun getAll(): List<WallpaperEntity>

    @Query("SELECT * FROM wallpapers WHERE favorite = 1 ORDER BY addedAt DESC")
    suspend fun getFavorites(): List<WallpaperEntity>

    @Query("SELECT * FROM wallpapers WHERE id = :id")
    suspend fun getById(id: Long): WallpaperEntity?

    @Query("SELECT sourceKey FROM wallpapers WHERE sourceKey IS NOT NULL")
    suspend fun getSourceKeys(): List<String>

    @Query("SELECT contentHash FROM wallpapers WHERE contentHash IS NOT NULL")
    suspend fun getContentHashes(): List<String>

    @Query("SELECT * FROM wallpapers WHERE contentHash IS NULL")
    suspend fun getMissingContentHashes(): List<WallpaperEntity>

    @Query("UPDATE wallpapers SET contentHash = :hash WHERE id = :id")
    suspend fun setContentHash(id: Long, hash: String)

    /** Rows whose cached suggestion is missing or was computed by an older algorithm. */
    @Query(
        "SELECT * FROM wallpapers WHERE suggestedCropLeft IS NULL " +
            "OR suggestionVersion IS NULL OR suggestionVersion != :version"
    )
    suspend fun getStaleSuggestions(version: Int): List<WallpaperEntity>

    @Query(
        "UPDATE wallpapers SET suggestedCropLeft = :left, suggestedCropTop = :top, " +
            "suggestedCropRight = :right, suggestedCropBottom = :bottom, " +
            "suggestionVersion = :version WHERE id = :id"
    )
    suspend fun setSuggestedCrop(
        id: Long,
        left: Float?,
        top: Float?,
        right: Float?,
        bottom: Float?,
        version: Int,
    )

    @Query("SELECT contentHash FROM deleted_imports")
    suspend fun getTombstones(): List<String>

    @Insert(entity = DeletedImport::class, onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTombstone(tombstone: DeletedImport)

    @Query("DELETE FROM deleted_imports WHERE contentHash = :hash")
    suspend fun removeTombstone(hash: String)

    @Insert
    suspend fun insert(entity: WallpaperEntity): Long

    @Update
    suspend fun update(entity: WallpaperEntity)

    @Delete
    suspend fun delete(entity: WallpaperEntity)

    @Query("UPDATE wallpapers SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query(
        "UPDATE wallpapers SET cropLeft = :left, cropTop = :top, cropRight = :right, cropBottom = :bottom WHERE id = :id"
    )
    suspend fun setCrop(id: Long, left: Float?, top: Float?, right: Float?, bottom: Float?)

    @Query("UPDATE wallpapers SET lastAppliedAt = :timestamp WHERE id = :id")
    suspend fun setLastApplied(id: Long, timestamp: Long)
}
