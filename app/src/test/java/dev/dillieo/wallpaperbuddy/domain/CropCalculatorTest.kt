package dev.dillieo.wallpaperbuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropCalculatorTest {

    private val delta = 1e-4f

    // Lenovo Tab M9 portrait resolution.
    private val frameW = 800
    private val frameH = 1340

    @Test
    fun `wide desktop image on portrait tablet crops centered horizontal slice`() {
        val crop = CropCalculator.autoFit(1920, 1080, frameW, frameH)
        // Full height is used.
        assertEquals(0f, crop.top, delta)
        assertEquals(1f, crop.bottom, delta)
        // Horizontally centered.
        assertEquals(1f - crop.right, crop.left, delta)
        // Cropped region matches the frame aspect ratio.
        val cropAspect = (crop.width * 1920) / (crop.height * 1080)
        assertEquals(frameW.toFloat() / frameH, cropAspect, delta)
    }

    @Test
    fun `tall image on portrait tablet crops centered vertical slice`() {
        val crop = CropCalculator.autoFit(1000, 4000, frameW, frameH)
        assertEquals(0f, crop.left, delta)
        assertEquals(1f, crop.right, delta)
        assertEquals(1f - crop.bottom, crop.top, delta)
        val cropAspect = (crop.width * 1000) / (crop.height * 4000)
        assertEquals(frameW.toFloat() / frameH, cropAspect, delta)
    }

    @Test
    fun `image with exact frame aspect uses whole image`() {
        val crop = CropCalculator.autoFit(1600, 2680, frameW, frameH)
        assertEquals(0f, crop.left, delta)
        assertEquals(0f, crop.top, delta)
        assertEquals(1f, crop.right, delta)
        assertEquals(1f, crop.bottom, delta)
    }

    @Test
    fun `autoFit works for landscape frame too`() {
        // Same math must hold if a future version crops for landscape screens.
        val crop = CropCalculator.autoFit(1000, 2000, 1340, 800)
        val cropAspect = (crop.width * 1000) / (crop.height * 2000)
        assertEquals(1340f / 800, cropAspect, delta)
    }

    @Test
    fun `toPixelRect clamps to image bounds`() {
        val rect = CropCalculator.toPixelRect(NormalizedRect(-0.5f, 0f, 1.5f, 1f), 100, 200)
        assertEquals(0, rect.left)
        assertEquals(100, rect.right)
        assertEquals(0, rect.top)
        assertEquals(200, rect.bottom)
    }

    @Test
    fun `toPixelRect never returns empty rect`() {
        val rect = CropCalculator.toPixelRect(NormalizedRect(0.5f, 0.5f, 0.5f, 0.5f), 100, 200)
        assertTrue(rect.width >= 1)
        assertTrue(rect.height >= 1)
    }

    @Test
    fun `sampleSize keeps decode at or above target`() {
        // 4000px crop for a 800px target: 4 is the largest power of two where
        // 4000/s >= 800 (4000/8 = 500 would undershoot).
        assertEquals(4, CropCalculator.sampleSize(4000, 4000, 800, 800))
        assertEquals(1, CropCalculator.sampleSize(800, 1340, 800, 1340))
        assertEquals(1, CropCalculator.sampleSize(400, 400, 800, 800))
    }

    @Test
    fun `sanitize repairs inverted and out-of-range rects`() {
        val fixed = CropCalculator.sanitize(NormalizedRect(0.9f, 1.2f, 0.1f, -0.3f))
        assertEquals(0.1f, fixed.left, delta)
        assertEquals(0.9f, fixed.right, delta)
        assertEquals(0f, fixed.top, delta)
        assertEquals(1f, fixed.bottom, delta)
    }

    @Test
    fun `sanitize falls back to full image for degenerate rects`() {
        val fixed = CropCalculator.sanitize(NormalizedRect(0.5f, 0.5f, 0.5f, 0.5f))
        assertEquals(NormalizedRect(0f, 0f, 1f, 1f), fixed)
    }
}
