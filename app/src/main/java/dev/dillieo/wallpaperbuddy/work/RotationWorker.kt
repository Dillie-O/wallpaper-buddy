package dev.dillieo.wallpaperbuddy.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.data.RotationOrder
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
        // Backfill a few missing crop suggestions per tick (bounded so this
        // never stalls the rotation). Runs regardless of folder-sync config.
        runCatching { container.imageRepository.ensureSuggestedCrops() }

        val config = settings.currentRotationSettings()
        val pool = when (config.pool) {
            RotationPool.ALL -> images.getAll()
            RotationPool.FAVORITES -> images.getFavorites()
        }
        if (pool.isEmpty()) return Result.success()

        var remainingQueue: List<Long>? = null
        val id = when (config.order) {
            RotationOrder.SHUFFLE -> {
                val pick = RotationQueue.next(
                    queue = RotationQueue.decode(settings.getShuffleQueue()),
                    poolIds = pool.map { it.id },
                    lastAppliedId = settings.getLastAppliedId(),
                )
                remainingQueue = pick.remainingQueue
                pick.id
            }
            RotationOrder.SEQUENTIAL -> RotationQueue.nextInOrder(
                orderedPoolIds = pool.sortedBy { it.addedAt }.map { it.id },
                lastAppliedId = settings.getLastAppliedId(),
            )
        } ?: return Result.success()
        val entity = pool.first { it.id == id }

        val applied = container.wallpaperApplier.apply(
            file = images.fileFor(entity),
            crop = entity.effectiveCrop,
            target = config.target,
        )
        if (applied) {
            remainingQueue?.let { settings.setShuffleQueue(RotationQueue.encode(it)) }
            settings.setLastAppliedId(id)
            images.markApplied(id)
            return Result.success()
        }
        return Result.retry()
    }
}
