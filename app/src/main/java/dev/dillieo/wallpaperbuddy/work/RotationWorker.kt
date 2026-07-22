package dev.dillieo.wallpaperbuddy.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.data.RotationPool
import dev.dillieo.wallpaperbuddy.domain.RotationQueue

/**
 * One rotation tick: sync the watched folder (if configured), pick the next
 * wallpaper from the shuffle queue, and apply it with its saved crop (or
 * auto-fit when none was saved).
 */
class RotationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as WallpaperBuddyApp).container
        val settings = container.settingsRepository
        val images = container.imageRepository

        // Pull in any new images from the sync folder first; a sync failure
        // should never block rotation itself.
        runCatching { container.folderSyncRepository.syncNow() }

        val config = settings.currentRotationSettings()
        val pool = when (config.pool) {
            RotationPool.ALL -> images.getAll()
            RotationPool.FAVORITES -> images.getFavorites()
        }
        if (pool.isEmpty()) return Result.success()

        val pick = RotationQueue.next(
            queue = RotationQueue.decode(settings.getShuffleQueue()),
            poolIds = pool.map { it.id },
            lastAppliedId = settings.getLastAppliedId(),
        )
        val id = pick.id ?: return Result.success()
        val entity = pool.first { it.id == id }

        val applied = container.wallpaperApplier.apply(
            file = images.fileFor(entity),
            crop = entity.savedCrop,
            target = config.target,
        )
        if (applied) {
            settings.setShuffleQueue(RotationQueue.encode(pick.remainingQueue))
            settings.setLastAppliedId(id)
            images.markApplied(id)
            return Result.success()
        }
        return Result.retry()
    }
}
