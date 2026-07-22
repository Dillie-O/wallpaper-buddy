package dev.dillieo.wallpaperbuddy.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Tombstone for a deleted wallpaper: folder sync won't re-import content the
 * user already deleted. Cleared if the user manually re-imports the image.
 */
@Entity(tableName = "deleted_imports")
data class DeletedImport(
    @PrimaryKey val contentHash: String,
)
