package dev.dillieo.wallpaperbuddy.domain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * Produces a coarse edge-energy grid from an image file for [SmartCrop].
 * Android-aware (decodes bitmaps), so it lives beside the other Android-aware
 * domain classes ([ScreenInfo], [WallpaperApplier]) rather than with the pure
 * math. Kept deliberately cheap: a heavily downsampled decode plus a single
 * gradient pass, so it's safe to run during import and background rotation.
 */
object EnergyAnalyzer {

    /** Max long-edge size of the analysis bitmap — coarse is fine for this. */
    private const val MAX_DIM = 160

    /** Returns null if the file can't be decoded (missing, corrupt, unsupported). */
    fun computeEnergyGrid(file: File): SmartCrop.EnergyGrid? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_DIM || bounds.outHeight / (sample * 2) >= MAX_DIM) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) {
            bitmap.recycle()
            return null
        }
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        bitmap.recycle()
        return energyFromArgb(pixels, w, h)
    }

    /**
     * The edge-energy grid for a block of ARGB pixels. Pure (no Android types)
     * so it can be unit-tested on real images (SmartCropRealImageTest feeds it
     * pre-decoded raw ARGB dumps of actual wallpapers).
     *
     * Central-difference gradient magnitude, squared. Squaring makes a small
     * area of strong edges (a character, hard linework) outweigh a large area of
     * weak gradients (sky, smooth ramps), so the crop gravitates to the actual
     * subject. Edge pixels reuse their nearest interior neighbor so the grid
     * stays fully populated.
     */
    fun energyFromArgb(pixels: IntArray, w: Int, h: Int): SmartCrop.EnergyGrid {
        val luma = FloatArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            luma[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }

        val energy = FloatArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val left = luma[y * w + (x - 1).coerceAtLeast(0)]
                val right = luma[y * w + (x + 1).coerceAtMost(w - 1)]
                val up = luma[(y - 1).coerceAtLeast(0) * w + x]
                val down = luma[(y + 1).coerceAtMost(h - 1) * w + x]
                val g = Math.abs(right - left) + Math.abs(down - up)
                energy[y * w + x] = g * g
            }
        }
        return SmartCrop.EnergyGrid(w, h, energy)
    }
}
