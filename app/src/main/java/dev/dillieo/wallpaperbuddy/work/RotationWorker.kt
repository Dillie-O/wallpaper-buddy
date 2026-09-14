package dev.dillieo.wallpaperbuddy.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.dillieo.wallpaperbuddy.AppContainer
import dev.dillieo.wallpaperbuddy.WallpaperBuddyApp
import dev.dillieo.wallpaperbuddy.data.RotationOrder
import dev.dillieo.wallpaperbuddy.data.RotationPool
import dev.dillieo.wallpaperbuddy.data.WallpaperTarget
import dev.dillieo.wallpaperbuddy.domain.ApplyResult
import dev.dillieo.wallpaperbuddy.domain.RotationQueue

/**
 * One rotation tick: pick the next wallpaper from the shuffle queue and apply
 * it with its saved crop (or auto-fit when none was saved), then sync the
 * watched folder and backfill crop suggestions.
 *
 * The wallpaper is applied **before** that housekeeping, deliberately. Rotation
 * runs as a cold-started background process that the system can kill at any
 * moment, and diagnostics showed ticks dying part-way through with nothing
 * applied. Folder sync and the suggestion backfill (which decodes bitmaps) were
 * the slow part — doing them first left a multi-second window in which a kill
 * lost the rotation entirely. The trade-off is that images newly discovered by
 * folder sync join the pool on the *next* tick rather than the current one.
 */
class RotationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as WallpaperBuddyApp).container
        val diagnostics = container.diagnosticsLog

        // The worker can start before the Application's own level load finishes,
        // so read it here too rather than risk dropping this tick's entries.
        // Guarded: an unreadable preferences file must not fail the rotation.
        runCatching { diagnostics.setLevel(container.settingsRepository.currentLogLevel()) }

        // Logged on every tick, successful or not: the gap between consecutive
        // "Rotation tick started" lines is the real-world rotation interval,
        // which is how deferred background work (Doze, App Standby) shows up.
        diagnostics.info(TAG, "Rotation tick started (attempt ${runAttemptCount + 1})")

        val result = rotate(container)

        // Housekeeping last — see the class comment. Neither step should ever
        // fail the tick, hence runCatching on both.
        runCatching { container.folderSyncRepository.syncNow() }
        runCatching { container.imageRepository.ensureSuggestedCrops() }

        return result
    }

    private suspend fun rotate(container: AppContainer): Result {
        val settings = container.settingsRepository
        val images = container.imageRepository
        val diagnostics = container.diagnosticsLog
        val applier = container.wallpaperApplier

        val config = settings.currentRotationSettings()
        logWallpaperState(container, config.target)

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

        return when (
            val result = applier.apply(
                file = images.fileFor(entity),
                crop = entity.effectiveCrop,
                target = config.target,
            )
        ) {
            is ApplyResult.Success -> {
                // Only advance the queue on a genuine success, so a failed tick
                // doesn't silently consume an image that never got displayed.
                remainingQueue?.let { settings.setShuffleQueue(RotationQueue.encode(it)) }
                settings.setLastAppliedId(id)
                // Stamped here for the same reason as the queue above: this is
                // the baseline RotationCatchUp measures the interval against,
                // and a tick that applied nothing must not count as a rotation.
                settings.setLastRotationAt(System.currentTimeMillis())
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

    /**
     * Records the system's wallpaper ID before we touch it, and warns when it
     * differs from the one stored at our last apply. A mismatch means something
     * changed the wallpaper behind our back — most often our own process being
     * killed mid-`setBitmap`, which registers a new ID without finishing the
     * image and is what leaves the system default on screen.
     */
    private suspend fun logWallpaperState(container: AppContainer, target: WallpaperTarget) {
        val diagnostics = container.diagnosticsLog
        val applier = container.wallpaperApplier
        val liveId = applier.currentWallpaperId(target)
        diagnostics.info(TAG, "Wallpaper state: id=$liveId, target=${target.name}")

        // getWallpaperId returns a negative number when no wallpaper of that kind
        // is configured, so only a positive recorded ID is a meaningful baseline.
        val recordedId = container.settingsRepository.getLastWallpaperId()
        if (recordedId != null && recordedId > 0 && liveId != recordedId) {
            diagnostics.warn(
                TAG,
                "Wallpaper changed outside the app: expected id $recordedId, found $liveId",
            )
        }
    }

    private companion object {
        const val TAG = "RotationWorker"
    }
}
