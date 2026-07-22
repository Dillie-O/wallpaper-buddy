package dev.dillieo.wallpaperbuddy.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Imports new images from a user-chosen folder (Storage Access Framework tree
 * grant) into the in-app library. Deduplicates by "name:size" so re-syncing the
 * same folder doesn't create copies.
 */
class FolderSyncRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    private val images: ImageRepository,
) {

    suspend fun setFolder(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        settings.setSyncFolderUri(uri.toString())
    }

    suspend fun clearFolder() {
        settings.setSyncFolderUri(null)
    }

    /** Human-readable name of the configured folder, or null when unset/inaccessible. */
    suspend fun folderName(): String? {
        val uriString = settings.currentRotationSettings().syncFolderUri ?: return null
        return runCatching {
            DocumentFile.fromTreeUri(context, Uri.parse(uriString))?.name
        }.getOrNull()
    }

    /**
     * Import images from the configured folder that aren't in the library yet.
     * Returns the number of newly imported images, or null when no folder is
     * configured or it is no longer readable.
     */
    suspend fun syncNow(): Int? = withContext(Dispatchers.IO) {
        val uriString = settings.currentRotationSettings().syncFolderUri ?: return@withContext null
        val tree = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(uriString)) }
            .getOrNull() ?: return@withContext null
        if (!tree.isDirectory || !tree.canRead()) return@withContext null

        images.ensureContentHashes()
        val existingKeys = images.getSourceKeys()
        var imported = 0
        for (file in tree.listFiles()) {
            val type = file.type ?: continue
            if (!file.isFile || !type.startsWith("image/")) continue
            val name = file.name ?: continue
            val key = "$name:${file.length()}"
            if (key in existingKeys) continue
            // importStream hash-dedups against the whole library (including
            // manual imports of the same image) and honors deletion tombstones.
            val outcome = images.importStream(file.uri, name, key, respectTombstones = true)
            if (outcome == ImportOutcome.IMPORTED) imported++
        }
        imported
    }
}
