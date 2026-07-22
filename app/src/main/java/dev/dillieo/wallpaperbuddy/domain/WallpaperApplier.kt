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
import dev.dillieo.wallpaperbuddy.data.WallpaperTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Crops a source image file to a normalized region and sets it as the device
 * wallpaper, scaled to the device's portrait screen resolution.
 */
class WallpaperApplier(private val context: Context) {

    /**
     * @param crop region to use; pass null to auto-fit (center-crop).
     * @return true on success.
     */
    suspend fun apply(file: File, crop: NormalizedRect?, target: WallpaperTarget): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val bitmap = renderForScreen(file, crop) ?: return@withContext false
                val manager = WallpaperManager.getInstance(context)
                val flags = when (target) {
                    WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                    WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                    WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                }
                manager.setBitmap(bitmap, null, true, flags)
                bitmap.recycle()
                true
            } catch (e: Exception) {
                false
            }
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
}
