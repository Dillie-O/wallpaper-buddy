package dev.dillieo.wallpaperbuddy.domain

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import dev.dillieo.wallpaperbuddy.data.DiagnosticsLog
import dev.dillieo.wallpaperbuddy.data.WallpaperTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Outcome of an apply attempt. Failures carry a reason so callers can log it. */
sealed interface ApplyResult {
    /** [wallpaperId] is the system's wallpaper ID after the change (0 if unreadable). */
    data class Success(val wallpaperId: Int) : ApplyResult

    data class Failed(val reason: String) : ApplyResult

    val succeeded: Boolean get() = this is Success
}

/**
 * Crops a source image file to a normalized region and sets it as the device
 * wallpaper, scaled to the device's portrait screen resolution.
 *
 * @param recordWallpaperId invoked with the system's new wallpaper ID after every
 *   successful apply. Wired here rather than at the call sites so *every* path
 *   that changes the wallpaper (rotation, quick-apply, the editor) keeps the
 *   stored ID current — otherwise [currentWallpaperId] drift checks would fire
 *   on ordinary user-initiated applies.
 */
class WallpaperApplier(
    private val context: Context,
    private val diagnostics: DiagnosticsLog,
    private val recordWallpaperId: suspend (Int) -> Unit = {},
) {

    /**
     * The system's current wallpaper ID for [target]'s primary surface, or 0 when
     * it can't be read. Comparing this against the last recorded ID detects a
     * wallpaper that changed behind the app's back (e.g. an interrupted system
     * write, another app, or a manual change).
     */
    fun currentWallpaperId(target: WallpaperTarget): Int = runCatching {
        WallpaperManager.getInstance(context).getWallpaperId(trackingFlag(target))
    }.getOrDefault(0)

    /**
     * Whether the system holds actual wallpaper *image data* for [target] —
     * distinct from [currentWallpaperId], which reports only the system's
     * record. The two can disagree: a wallpaper that reverted to the system
     * default while its ID stayed unchanged would read as "absent" here.
     *
     * On this project's device the call throws instead of answering, so the
     * failure is reported with its exception type rather than a bare "unknown"
     * — enough to confirm whether the platform is withholding read access
     * (which needs a storage permission not worth adding for a diagnostic)
     * before dropping this probe entirely.
     */
    fun describeWallpaperData(target: WallpaperTarget): String = try {
        WallpaperManager.getInstance(context)
            .getWallpaperFile(trackingFlag(target))
            // The descriptor is ours to close.
            ?.use { "present" } ?: "absent"
    } catch (e: Exception) {
        "unavailable (${e.javaClass.simpleName})"
    }

    /**
     * @param crop region to use; pass null to auto-fit (center-crop).
     */
    suspend fun apply(file: File, crop: NormalizedRect?, target: WallpaperTarget): ApplyResult =
        withContext(Dispatchers.IO) {
            try {
                val bitmap = renderForScreen(file, crop) ?: run {
                    // Distinguish a vanished file from an undecodable one — the
                    // former means the library and disk have drifted apart.
                    val reason = if (file.exists()) "could not decode" else "file is missing"
                    diagnostics.warn(TAG, "Cannot render ${file.name}: $reason")
                    return@withContext ApplyResult.Failed(reason)
                }
                val manager = WallpaperManager.getInstance(context)
                val id = try {
                    manager.setBitmap(bitmap, null, true, flagsFor(target))
                } finally {
                    // Recycle even when setBitmap throws — this is a screen-sized
                    // ARGB_8888 bitmap and the failure path runs in the background.
                    bitmap.recycle()
                }
                // setBitmap returns 0 *without throwing* when the system failed to
                // store the wallpaper. Treating that as success would advance the
                // rotation queue past an image that never actually appeared.
                if (id == 0) {
                    diagnostics.warn(TAG, "setBitmap reported failure (id 0) for ${file.name}")
                    return@withContext ApplyResult.Failed("setBitmap returned 0")
                }
                val trackedId = currentWallpaperId(target)
                recordWallpaperId(trackedId)
                diagnostics.info(TAG, "Applied ${file.name} to ${target.name} (wallpaper id $trackedId)")
                ApplyResult.Success(trackedId)
            } catch (e: Exception) {
                diagnostics.error(TAG, "Failed to apply wallpaper from ${file.name}", e)
                ApplyResult.Failed(e.toString())
            }
        }

    private fun flagsFor(target: WallpaperTarget): Int = when (target) {
        WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
        WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
        WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    }

    /** Single surface to track for drift; BOTH follows the home screen. */
    private fun trackingFlag(target: WallpaperTarget): Int = when (target) {
        WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
        else -> WallpaperManager.FLAG_SYSTEM
    }

    /**
     * Decode just the visible region (memory-safe for huge source images) and
     * compose it onto a screen-sized canvas. Crops that reach past the image
     * edge (zoomed out) get black letterbox bars.
     */
    private fun renderForScreen(file: File, crop: NormalizedRect?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val imageW = bounds.outWidth
        val imageH = bounds.outHeight
        if (imageW <= 0 || imageH <= 0) return null

        val screen = ScreenInfo.portraitSize(context)
        val autoFit = { CropCalculator.autoFit(imageW, imageH, screen.width, screen.height) }
        var effectiveCrop = CropCalculator.ensureValid(crop ?: autoFit())
        val placement = CropCalculator.placement(effectiveCrop)
            ?: CropCalculator.placement(autoFit().also { effectiveCrop = it })
            ?: return null

        val region = CropCalculator.toPixelRect(
            NormalizedRect(placement.srcLeft, placement.srcTop, placement.srcRight, placement.srcBottom),
            imageW, imageH,
        )
        val dstLeft = placement.dstLeftFrac * screen.width
        val dstTop = placement.dstTopFrac * screen.height
        val dstRight = placement.dstRightFrac * screen.width
        val dstBottom = placement.dstBottomFrac * screen.height

        @Suppress("DEPRECATION")
        val decoder = file.inputStream().use { input ->
            BitmapRegionDecoder.newInstance(input, false)
        } ?: return null

        val decoded = try {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = CropCalculator.sampleSize(
                    region.width,
                    region.height,
                    (dstRight - dstLeft).toInt().coerceAtLeast(1),
                    (dstBottom - dstTop).toInt().coerceAtLeast(1),
                )
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            decoder.decodeRegion(
                Rect(region.left, region.top, region.right, region.bottom),
                opts,
            )
        } finally {
            decoder.recycle()
        } ?: return null

        val output = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        Canvas(output).apply {
            drawColor(Color.BLACK)
            drawBitmap(
                decoded,
                null,
                RectF(dstLeft, dstTop, dstRight, dstBottom),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
        }
        decoded.recycle()
        return output
    }

    private companion object {
        const val TAG = "WallpaperApplier"
    }
}
