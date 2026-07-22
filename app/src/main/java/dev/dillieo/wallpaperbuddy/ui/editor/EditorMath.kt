package dev.dillieo.wallpaperbuddy.ui.editor

import dev.dillieo.wallpaperbuddy.domain.CropCalculator
import dev.dillieo.wallpaperbuddy.domain.NormalizedRect
import kotlin.math.max

/**
 * Pure math for the crop editor's pan/zoom transform.
 *
 * Coordinate model: the image is drawn scaled by `s = coverScale * zoom` and
 * positioned so its center sits at frameCenter + (offsetX, offsetY), all in
 * canvas pixels. zoom >= 1 and clamped offsets guarantee the crop frame is
 * always fully covered by the image.
 */
object EditorMath {

    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 8f

    /** Scale at which the image exactly covers the frame (center-crop scale). */
    fun coverScale(imageW: Float, imageH: Float, frameW: Float, frameH: Float): Float =
        max(frameW / imageW, frameH / imageH)

    /** Largest allowed |offset| on one axis so the frame stays inside the image. */
    fun maxOffset(imageDim: Float, scale: Float, frameDim: Float): Float =
        ((imageDim * scale - frameDim) / 2f).coerceAtLeast(0f)

    fun clampOffsets(
        imageW: Float,
        imageH: Float,
        frameW: Float,
        frameH: Float,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
    ): Pair<Float, Float> {
        val s = coverScale(imageW, imageH, frameW, frameH) * zoom
        val maxX = maxOffset(imageW, s, frameW)
        val maxY = maxOffset(imageH, s, frameH)
        return offsetX.coerceIn(-maxX, maxX) to offsetY.coerceIn(-maxY, maxY)
    }

    /** The normalized image region currently visible inside the frame. */
    fun cropForTransform(
        imageW: Float,
        imageH: Float,
        frameW: Float,
        frameH: Float,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
    ): NormalizedRect {
        val s = coverScale(imageW, imageH, frameW, frameH) * zoom
        return CropCalculator.sanitize(
            NormalizedRect(
                left = 0.5f - (frameW / 2f + offsetX) / (s * imageW),
                top = 0.5f - (frameH / 2f + offsetY) / (s * imageH),
                right = 0.5f + (frameW / 2f - offsetX) / (s * imageW),
                bottom = 0.5f + (frameH / 2f - offsetY) / (s * imageH),
            )
        )
    }

    /**
     * Inverse of [cropForTransform]: reconstruct (zoom, offsetX, offsetY) that
     * shows the given crop in the frame. Used to restore a saved crop.
     */
    fun transformForCrop(
        crop: NormalizedRect,
        imageW: Float,
        imageH: Float,
        frameW: Float,
        frameH: Float,
    ): Triple<Float, Float, Float> {
        val cover = coverScale(imageW, imageH, frameW, frameH)
        val s = frameW / (imageW * crop.width)
        val zoom = (s / cover).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val effective = cover * zoom
        val offsetX = effective * imageW * (0.5f - crop.left) - frameW / 2f
        val offsetY = effective * imageH * (0.5f - crop.top) - frameH / 2f
        val (cx, cy) = clampOffsets(imageW, imageH, frameW, frameH, zoom, offsetX, offsetY)
        return Triple(zoom, cx, cy)
    }
}
