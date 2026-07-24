package dev.dillieo.wallpaperbuddy.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import dev.dillieo.wallpaperbuddy.domain.NormalizedRect

@Entity(tableName = "wallpapers")
data class WallpaperEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** File name inside the app's private wallpapers directory. */
    val fileName: String,
    /** Original display name of the imported image, for the UI. */
    val displayName: String,
    val width: Int,
    val height: Int,
    val favorite: Boolean = false,
    /** Saved manual crop as a normalized rect; all four null = no custom crop. */
    val cropLeft: Float? = null,
    val cropTop: Float? = null,
    val cropRight: Float? = null,
    val cropBottom: Float? = null,
    /** Dedup key ("name:size") when imported by folder sync; null for manual imports. */
    val sourceKey: String? = null,
    /** SHA-256 of the image bytes; used to block duplicate imports from any source. */
    val contentHash: String? = null,
    /** Content-aware suggested crop (edge-density heuristic); all four null = not yet computed. */
    val suggestedCropLeft: Float? = null,
    val suggestedCropTop: Float? = null,
    val suggestedCropRight: Float? = null,
    val suggestedCropBottom: Float? = null,
    /** Algorithm version the cached suggestion was computed with (null = legacy/stale). */
    val suggestionVersion: Int? = null,
    val addedAt: Long,
    val lastAppliedAt: Long? = null,
) {
    val savedCrop: NormalizedRect?
        get() {
            val l = cropLeft ?: return null
            val t = cropTop ?: return null
            val r = cropRight ?: return null
            val b = cropBottom ?: return null
            return NormalizedRect(l, t, r, b)
        }

    val suggestedCrop: NormalizedRect?
        get() {
            val l = suggestedCropLeft ?: return null
            val t = suggestedCropTop ?: return null
            val r = suggestedCropRight ?: return null
            val b = suggestedCropBottom ?: return null
            return NormalizedRect(l, t, r, b)
        }

    /** Crop rotation and quick-apply should use: a manual crop wins, else the suggestion. */
    val effectiveCrop: NormalizedRect?
        get() = savedCrop ?: suggestedCrop
}
