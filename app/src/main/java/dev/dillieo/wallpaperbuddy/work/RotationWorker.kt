package dev.dillieo.wallpaperbuddy.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.data.RotationOrder
import dev.dillieo.wallpaperbuddy.data.RotationPool
import dev.dillieo.wallpaperbuddy.domain.ApplyResult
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
        val diagnostics = container.diagnosticsLog

        // Logged on every tick, successful or not: the gap between consecutive
        // "Rotation tick started" lines is the real-world rotation interval,
        // which is how deferred background work (Doze, App Standby) shows up.
        diagnostics.info(TAG, "Rotation tick started (attempt ${runAttemptCount + 1})")

        // Pull in any new images from the sync folder first; a sync failure
        // should never block rotation itself.
        runCatching { container.folderSyncRepository.syncNow() }
        // Backfill a few missing crop suggestions per tick (bounded so this
        // never stalls the rotation). Runs regardless of folder-sync config.
        runCatching { container.imageRepository.ensureSuggestedCrops() }

        val config = settings.currentRotationSettings()

        // Diagnostic only: if the live wallpaper ID no longer matches what we
        // recorded on our last apply, something changed it behind our back — an
        // interrupted system write, another app, or a wallpaper set outside this
        // app. We re-apply this tick regardless; this just leaves a breadcrumb.
        // getWallpaperId returns a negative number when no wallpaper of that kind
        // is configured, so only a positive recorded ID is a meaningful baseline.
        val recordedId = settings.getLastWallpaperId()
        if (recordedId != null && recordedId > 0) {
            val liveId = container.wallpaperApplier.currentWallpaperId(config.target)
            if (liveId != recordedId) {
                diagnostics.warn(
                    TAG,
                    "Wallpaper changed outside the app: expected id $recordedId, found $liveId",
                )
            }
        }

        val pool = when (config.pool) {
            RotationPool.ALL -> images.getAll()
            RotationPool.FAVORITES -> images.getFavorites()
        }
        if (pool.isEmpty()) {
            diagnostics.warn(TAG, "Nothing to rotate: the ${config.pool.name} pool is empty")
            return Result.success()
        }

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

        return when (val result = container.wallpaperApplier.apply(
            file = images.fileFor(entity),
            crop = entity.effectiveCrop,
            target = config.target,
        )) {
            is ApplyResult.Success -> {
                // Only advance the queue on a genuine success, so a failed tick
                // doesn't silently consume an image that never got displayed.
                remainingQueue?.let { settings.setShuffleQueue(RotationQueue.encode(it)) }
                settings.setLastAppliedId(id)
                images.markApplied(id)
                Result.success()
            }
            is ApplyResult.Failed -> {
                diagnostics.warn(
                    TAG,
                    "Rotation tick failed for '${entity.displayName}': ${result.reason} — will retry",
                )
                Result.retry()
            }
        }
    }

    private companion object {
        const val TAG = "RotationWorker"
    }
}
