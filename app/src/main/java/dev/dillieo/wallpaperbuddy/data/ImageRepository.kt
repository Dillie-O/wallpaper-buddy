package dev.dillieo.wallpaperbuddy.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import dev.dillieo.wallpaperbuddy.data.db.DeletedImport
import dev.dillieo.wallpaperbuddy.data.db.WallpaperDao
import dev.dillieo.wallpaperbuddy.data.db.WallpaperEntity
import dev.dillieo.wallpaperbuddy.domain.EnergyAnalyzer
import dev.dillieo.wallpaperbuddy.domain.NormalizedRect
import dev.dillieo.wallpaperbuddy.domain.ScreenInfo
import dev.dillieo.wallpaperbuddy.domain.SmartCrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID

enum class ImportOutcome {
    IMPORTED,

    /** Identical content is already in the library. */
    DUPLICATE,

    /** The user deleted this content before; folder sync must not resurrect it. */
    TOMBSTONED,

    FAILED,
}

data class ImportSummary(val imported: Int, val duplicates: Int, val failed: Int)

/**
 * Owns the app-private wallpaper files and their Room metadata.
 * Imported images are copied into filesDir/wallpapers so background rotation
 * never depends on external storage permissions. Duplicate content (by
 * SHA-256) is never imported twice, regardless of source.
 */
class ImageRepository(
    private val context: Context,
    private val dao: WallpaperDao,
    private val diagnostics: DiagnosticsLog,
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
     * Duplicates already in the library are skipped; manually importing
     * something previously deleted is honored (its tombstone is cleared).
     */
    suspend fun importUris(uris: List<Uri>): ImportSummary = withContext(Dispatchers.IO) {
        ensureContentHashes()
        ensureSuggestedCrops()
        var imported = 0
        var duplicates = 0
        var failed = 0
        for (uri in uris) {
            val displayName = runCatching { queryDisplayName(uri) }.getOrNull() ?: "wallpaper"
            when (importStream(uri, displayName, sourceKey = null, respectTombstones = false)) {
                ImportOutcome.IMPORTED -> imported++
                ImportOutcome.DUPLICATE, ImportOutcome.TOMBSTONED -> duplicates++
                ImportOutcome.FAILED -> failed++
            }
        }
        ImportSummary(imported, duplicates, failed)
    }

    /**
     * Copy a single content URI into app storage with content-hash dedup.
     *
     * @param respectTombstones true for automated imports (folder sync), which
     *   must not re-add content the user deleted; false for explicit manual
     *   imports, which clear any tombstone instead.
     */
    suspend fun importStream(
        uri: Uri,
        displayName: String,
        sourceKey: String?,
        respectTombstones: Boolean,
    ): ImportOutcome = importFrom(displayName, sourceKey, respectTombstones) {
        context.contentResolver.openInputStream(uri)
    }

    /** Names of the sample wallpapers bundled in assets/samples (may be empty). */
    fun sampleAssetNames(): List<String> =
        runCatching { context.assets.list(SAMPLES_DIR)?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { name -> SAMPLE_EXTENSIONS.any { name.lowercase().endsWith(it) } }
            .sorted()

    /**
     * Import the bundled sample wallpapers, so a new install has something to
     * try the auto-fit and smart crop on. An explicit action, so a sample the
     * user deleted earlier is allowed back in.
     */
    suspend fun importSamples(): ImportSummary = withContext(Dispatchers.IO) {
        var imported = 0
        var duplicates = 0
        var failed = 0
        for (name in sampleAssetNames()) {
            val outcome = importFrom(sampleDisplayName(name), "$SAMPLE_KEY_PREFIX$name", respectTombstones = false) {
                context.assets.open("$SAMPLES_DIR/$name")
            }
            when (outcome) {
                ImportOutcome.IMPORTED -> imported++
                ImportOutcome.DUPLICATE, ImportOutcome.TOMBSTONED -> duplicates++
                ImportOutcome.FAILED -> failed++
            }
        }
        ImportSummary(imported, duplicates, failed)
    }

    /** "great-wave_hokusai.jpg" -> "Great wave hokusai". */
    private fun sampleDisplayName(assetName: String): String =
        assetName.substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .replaceFirstChar { it.uppercase() }

    /** Shared import path: copy, validate, dedup, register, suggest a crop. */
    private suspend fun importFrom(
        displayName: String,
        sourceKey: String?,
        respectTombstones: Boolean,
        open: () -> java.io.InputStream?,
    ): ImportOutcome = withContext(Dispatchers.IO) {
        val file = File(wallpaperDir, "${UUID.randomUUID()}.img")
        try {
            open()?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext ImportOutcome.FAILED

            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                file.delete()
                return@withContext ImportOutcome.FAILED
            }

            val hash = sha256(file)
            if (hash in dao.getContentHashes()) {
                file.delete()
                return@withContext ImportOutcome.DUPLICATE
            }
            if (hash in dao.getTombstones()) {
                if (respectTombstones) {
                    file.delete()
                    return@withContext ImportOutcome.TOMBSTONED
                }
                dao.removeTombstone(hash)
            }

            val id = dao.insert(
                WallpaperEntity(
                    fileName = file.name,
                    displayName = displayName,
                    width = opts.outWidth,
                    height = opts.outHeight,
                    sourceKey = sourceKey,
                    contentHash = hash,
                    addedAt = System.currentTimeMillis(),
                )
            )
            // Ready a suggestion immediately so the first apply/rotation uses it.
            runCatching { computeAndCacheSuggestedCrop(id, file, opts.outWidth, opts.outHeight) }
            ImportOutcome.IMPORTED
        } catch (e: Exception) {
            diagnostics.error(TAG, "Failed to import '$displayName'", e)
            file.delete()
            ImportOutcome.FAILED
        }
    }

    suspend fun delete(entity: WallpaperEntity) = withContext(Dispatchers.IO) {
        val file = fileFor(entity)
        val hash = entity.contentHash
            ?: file.takeIf { it.exists() }?.let { runCatching { sha256(it) }.getOrNull() }
        hash?.let { dao.addTombstone(DeletedImport(it)) }
        file.delete()
        dao.delete(entity)
    }

    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)

    suspend fun saveCrop(id: Long, left: Float, top: Float, right: Float, bottom: Float) =
        dao.setCrop(id, left, top, right, bottom)

    suspend fun clearCrop(id: Long) = dao.setCrop(id, null, null, null, null)

    suspend fun markApplied(id: Long) = dao.setLastApplied(id, System.currentTimeMillis())

    suspend fun getSourceKeys(): Set<String> = dao.getSourceKeys().toSet()

    /** Backfill hashes for rows imported before the dedup feature existed. */
    suspend fun ensureContentHashes() = withContext(Dispatchers.IO) {
        for (entity in dao.getMissingContentHashes()) {
            val file = fileFor(entity)
            if (file.exists()) {
                runCatching { dao.setContentHash(entity.id, sha256(file)) }
            }
        }
    }

    /**
     * Compute the content-aware suggested crop for one image and cache it.
     * Returns null (leaving the columns null) if the image can't be analyzed —
     * callers fall through to plain auto-fit in that case.
     */
    private suspend fun computeAndCacheSuggestedCrop(
        id: Long,
        file: File,
        width: Int,
        height: Int,
    ): NormalizedRect? = withContext(Dispatchers.IO) {
        val grid = EnergyAnalyzer.computeEnergyGrid(file) ?: return@withContext null
        val screen = ScreenInfo.portraitSize(context)
        val crop = SmartCrop.suggestCrop(grid, width, height, screen.width, screen.height)
        runCatching {
            dao.setSuggestedCrop(
                id, crop.left, crop.top, crop.right, crop.bottom, SmartCrop.ALGORITHM_VERSION,
            )
        }
        crop
    }

    /** True when [entity]'s cached suggestion is missing or from an older algorithm. */
    private fun WallpaperEntity.hasCurrentSuggestion(): Boolean =
        suggestedCrop != null && suggestionVersion == SmartCrop.ALGORITHM_VERSION

    /**
     * The suggested crop for one image, (re)computing and caching it when it's
     * missing or was produced by an older algorithm version. Returns null only
     * when the image can't be decoded (callers then fall back to plain auto-fit).
     */
    suspend fun ensureSuggestionFor(entity: WallpaperEntity): NormalizedRect? =
        withContext(Dispatchers.IO) {
            if (entity.hasCurrentSuggestion()) return@withContext entity.suggestedCrop
            val file = fileFor(entity)
            if (!file.exists()) return@withContext entity.suggestedCrop
            computeAndCacheSuggestedCrop(entity.id, file, entity.width, entity.height)
        }

    /**
     * Backfill suggested crops for rows that are missing one or were computed by
     * an older algorithm version (so a metric change re-frames existing images).
     * Bounded per call because each row decodes a bitmap — an unbounded pass
     * could stall a rotation tick, so work spreads across successive calls and
     * self-terminates once caught up.
     */
    suspend fun ensureSuggestedCrops(limit: Int = 8) = withContext(Dispatchers.IO) {
        for (entity in dao.getStaleSuggestions(SmartCrop.ALGORITHM_VERSION).take(limit)) {
            val file = fileFor(entity)
            if (file.exists()) {
                runCatching { computeAndCacheSuggestedCrop(entity.id, file, entity.width, entity.height) }
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun queryDisplayName(uri: Uri): String? =
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }

    private companion object {
        /** Bundled sample wallpapers live in app/src/main/assets/samples. */
        private const val SAMPLES_DIR = "samples"
        private const val SAMPLE_KEY_PREFIX = "sample:"
        private val SAMPLE_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp")

        const val TAG = "ImageRepository"
    }
}
