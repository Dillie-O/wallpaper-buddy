package dev.dillieo.wallpaperbuddy.domain

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A crop region expressed as fractions of the source image dimensions,
 * so it is independent of image resolution and device screen size.
 * left < right and top < bottom. Values are usually within [0, 1], but may
 * extend outside when the user zooms out past the image edge — the area
 * beyond the image renders as black letterbox bars.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** A pixel-space rectangle. Plain data class so domain code stays JVM-testable. */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

object CropCalculator {

    /**
     * Center-crop ("auto-fit") region: the largest centered region of the image
     * that matches the frame's aspect ratio. Scaling this region to the frame
     * fills the screen with no letterboxing.
     */
    fun autoFit(imageWidth: Int, imageHeight: Int, frameWidth: Int, frameHeight: Int): NormalizedRect {
        require(imageWidth > 0 && imageHeight > 0) { "image dimensions must be positive" }
        require(frameWidth > 0 && frameHeight > 0) { "frame dimensions must be positive" }

        val imageAspect = imageWidth.toFloat() / imageHeight
        val frameAspect = frameWidth.toFloat() / frameHeight

        return if (imageAspect > frameAspect) {
            // Image is wider than the frame: full height, centered horizontal slice.
            val visibleWidthFraction = frameAspect / imageAspect
            val margin = (1f - visibleWidthFraction) / 2f
            NormalizedRect(margin, 0f, margin + visibleWidthFraction, 1f)
        } else {
            // Image is taller than the frame: full width, centered vertical slice.
            val visibleHeightFraction = imageAspect / frameAspect
            val margin = (1f - visibleHeightFraction) / 2f
            NormalizedRect(0f, margin, 1f, margin + visibleHeightFraction)
        }
    }

    /**
     * Convert a normalized crop to source-image pixel coordinates, clamped to the
     * image bounds and guaranteed to be at least 1x1.
     */
    fun toPixelRect(crop: NormalizedRect, imageWidth: Int, imageHeight: Int): PixelRect {
        val left = (crop.left * imageWidth).roundToInt().coerceIn(0, imageWidth - 1)
        val top = (crop.top * imageHeight).roundToInt().coerceIn(0, imageHeight - 1)
        val right = (crop.right * imageWidth).roundToInt().coerceIn(left + 1, imageWidth)
        val bottom = (crop.bottom * imageHeight).roundToInt().coerceIn(top + 1, imageHeight)
        return PixelRect(left, top, right, bottom)
    }

    /**
     * Largest power-of-two sample size that still decodes the crop at or above
     * the target output size (BitmapFactory.inSampleSize semantics).
     */
    fun sampleSize(cropWidth: Int, cropHeight: Int, targetWidth: Int, targetHeight: Int): Int {
        var sample = 1
        while (cropWidth / (sample * 2) >= targetWidth && cropHeight / (sample * 2) >= targetHeight) {
            sample *= 2
        }
        return sample
    }

    /**
     * Sanitize a crop loaded from persistence: fix ordering, reject absurd
     * values, and fall back to the full image if degenerate. Unlike a [0,1]
     * clamp, this preserves regions extending past the image edge (letterbox).
     */
    fun ensureValid(crop: NormalizedRect): NormalizedRect {
        val left = min(crop.left, crop.right).coerceIn(-3f, 4f)
        val right = max(crop.left, crop.right).coerceIn(-3f, 4f)
        val top = min(crop.top, crop.bottom).coerceIn(-3f, 4f)
        val bottom = max(crop.top, crop.bottom).coerceIn(-3f, 4f)
        return if (right - left < 0.01f || bottom - top < 0.01f) {
            NormalizedRect(0f, 0f, 1f, 1f)
        } else {
            NormalizedRect(left, top, right, bottom)
        }
    }

    /**
     * How the image lands inside the output when [crop] is rendered: the
     * portion of the image that is visible (normalized, clamped to the image)
     * and where it sits in the output, as fractions of output size. When the
     * crop reaches past the image edge the destination shrinks inward,
     * leaving letterbox bars.
     */
    data class Placement(
        val srcLeft: Float,
        val srcTop: Float,
        val srcRight: Float,
        val srcBottom: Float,
        val dstLeftFrac: Float,
        val dstTopFrac: Float,
        val dstRightFrac: Float,
        val dstBottomFrac: Float,
    )

    /** Returns null when the crop doesn't overlap the image at all. */
    fun placement(crop: NormalizedRect): Placement? {
        val srcLeft = max(0f, crop.left)
        val srcTop = max(0f, crop.top)
        val srcRight = min(1f, crop.right)
        val srcBottom = min(1f, crop.bottom)
        if (srcRight - srcLeft <= 0f || srcBottom - srcTop <= 0f) return null
        return Placement(
            srcLeft = srcLeft,
            srcTop = srcTop,
            srcRight = srcRight,
            srcBottom = srcBottom,
            dstLeftFrac = (srcLeft - crop.left) / crop.width,
            dstTopFrac = (srcTop - crop.top) / crop.height,
            dstRightFrac = (srcRight - crop.left) / crop.width,
            dstBottomFrac = (srcBottom - crop.top) / crop.height,
        )
    }
}
