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
    fun `ensureValid repairs inverted rects`() {
        val fixed = CropCalculator.ensureValid(NormalizedRect(0.9f, 1.2f, 0.1f, -0.3f))
        assertEquals(0.1f, fixed.left, delta)
        assertEquals(0.9f, fixed.right, delta)
        assertEquals(-0.3f, fixed.top, delta)
        assertEquals(1.2f, fixed.bottom, delta)
    }

    @Test
    fun `ensureValid preserves letterbox crops extending past the image`() {
        val crop = NormalizedRect(-0.25f, 0f, 1.25f, 1f)
        assertEquals(crop, CropCalculator.ensureValid(crop))
    }

    @Test
    fun `ensureValid falls back to full image for degenerate rects`() {
        val fixed = CropCalculator.ensureValid(NormalizedRect(0.5f, 0.5f, 0.5f, 0.5f))
        assertEquals(NormalizedRect(0f, 0f, 1f, 1f), fixed)
    }

    @Test
    fun `placement of an in-bounds crop fills the whole output`() {
        val placement = CropCalculator.placement(NormalizedRect(0.2f, 0.1f, 0.8f, 0.9f))!!
        assertEquals(0.2f, placement.srcLeft, delta)
        assertEquals(0.8f, placement.srcRight, delta)
        assertEquals(0f, placement.dstLeftFrac, delta)
        assertEquals(0f, placement.dstTopFrac, delta)
        assertEquals(1f, placement.dstRightFrac, delta)
        assertEquals(1f, placement.dstBottomFrac, delta)
    }

    @Test
    fun `placement of a zoomed-out crop letterboxes symmetrically`() {
        // Crop 50% wider than the image, centered: image occupies the middle
        // two-thirds of the output with equal bars either side.
        val placement = CropCalculator.placement(NormalizedRect(-0.25f, 0f, 1.25f, 1f))!!
        assertEquals(0f, placement.srcLeft, delta)
        assertEquals(1f, placement.srcRight, delta)
        assertEquals(1f / 6f, placement.dstLeftFrac, delta)
        assertEquals(5f / 6f, placement.dstRightFrac, delta)
        assertEquals(0f, placement.dstTopFrac, delta)
        assertEquals(1f, placement.dstBottomFrac, delta)
    }

    @Test
    fun `placement is null when crop misses the image entirely`() {
        assertEquals(null, CropCalculator.placement(NormalizedRect(1.5f, 0f, 2.5f, 1f)))
    }
}
