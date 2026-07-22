package dev.dillieo.wallpaperbuddy.domain

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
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
     * Decode just the cropped region (memory-safe for huge source images) and
     * scale it to exactly the screen's portrait resolution.
     */
    private fun renderForScreen(file: File, crop: NormalizedRect?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val imageW = bounds.outWidth
        val imageH = bounds.outHeight
        if (imageW <= 0 || imageH <= 0) return null

        val screen = ScreenInfo.portraitSize(context)
        val effectiveCrop = CropCalculator.sanitize(
            crop ?: CropCalculator.autoFit(imageW, imageH, screen.width, screen.height)
        )
        val region = CropCalculator.toPixelRect(effectiveCrop, imageW, imageH)

        @Suppress("DEPRECATION")
        val decoder = file.inputStream().use { input ->
            BitmapRegionDecoder.newInstance(input, false)
        } ?: return null

        val decoded = try {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = CropCalculator.sampleSize(
                    region.width, region.height, screen.width, screen.height,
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

        if (decoded.width == screen.width && decoded.height == screen.height) return decoded
        val scaled = Bitmap.createScaledBitmap(decoded, screen.width, screen.height, true)
        if (scaled != decoded) decoded.recycle()
        return scaled
    }
}
