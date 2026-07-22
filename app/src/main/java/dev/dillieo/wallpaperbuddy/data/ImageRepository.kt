package dev.dillieo.wallpaperbuddy.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import dev.dillieo.wallpaperbuddy.data.db.WallpaperDao
import dev.dillieo.wallpaperbuddy.data.db.WallpaperEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Owns the app-private wallpaper files and their Room metadata.
 * Imported images are copied into filesDir/wallpapers so background rotation
 * never depends on external storage permissions.
 */
class ImageRepository(
    private val context: Context,
    private val dao: WallpaperDao,
) {
    private val wallpaperDir: File
        get() = File(context.filesDir, "wallpapers").apply { mkdirs() }

    fun observeAll(): Flow<List<WallpaperEntity>> = dao.observeAll()

    suspend fun getAll(): List<WallpaperEntity> = dao.getAll()

    suspend fun getFavorites(): List<WallpaperEntity> = dao.getFavorites()

    suspend fun getById(id: Long): WallpaperEntity? = dao.getById(id)

    fun fileFor(entity: WallpaperEntity): File = File(wallpaperDir, entity.fileName)

    /**
     * Copy the given content URIs into app storage and register them.
     * Returns the number of successfully imported images.
     */
    suspend fun importUris(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        var imported = 0
        for (uri in uris) {
            try {
                val displayName = queryDisplayName(uri) ?: "wallpaper"
                if (importStream(uri, displayName, sourceKey = null) != null) imported++
            } catch (_: Exception) {
                // Skip unreadable entries; keep importing the rest.
            }
        }
        imported
    }

    /**
     * Copy a single content URI into app storage. Returns the new row id, or
     * null if the content could not be decoded as an image.
     */
    suspend fun importStream(uri: Uri, displayName: String, sourceKey: String?): Long? =
        withContext(Dispatchers.IO) {
            val file = File(wallpaperDir, "${UUID.randomUUID()}.img")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                } ?: return@withContext null

                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                    file.delete()
                    return@withContext null
                }

                dao.insert(
                    WallpaperEntity(
                        fileName = file.name,
                        displayName = displayName,
                        width = opts.outWidth,
                        height = opts.outHeight,
                        sourceKey = sourceKey,
                        addedAt = System.currentTimeMillis(),
                    )
                )
            } catch (e: Exception) {
                file.delete()
                null
            }
        }

    suspend fun delete(entity: WallpaperEntity) = withContext(Dispatchers.IO) {
        fileFor(entity).delete()
        dao.delete(entity)
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)

    suspend fun saveCrop(id: Long, left: Float, top: Float, right: Float, bottom: Float) =
        dao.setCrop(id, left, top, right, bottom)

    suspend fun clearCrop(id: Long) = dao.setCrop(id, null, null, null, null)

    suspend fun markApplied(id: Long) = dao.setLastApplied(id, System.currentTimeMillis())

    suspend fun getSourceKeys(): Set<String> = dao.getSourceKeys().toSet()

    private fun queryDisplayName(uri: Uri): String? =
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
}
