package dev.dillieo.wallpaperbuddy.ui.editor

import dev.dillieo.wallpaperbuddy.domain.CropCalculator
import dev.dillieo.wallpaperbuddy.domain.NormalizedRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorMathTest {

    private val delta = 1e-3f

    // A 1920x1080 desktop wallpaper edited in a 400x670 on-screen frame
    // (same aspect as an 800x1340 tablet screen).
    private val imageW = 1920f
    private val imageH = 1080f
    private val frameW = 400f
    private val frameH = 670f

    @Test
    fun `default transform equals auto-fit crop`() {
        val crop = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, 1f, 0f, 0f)
        val autoFit = CropCalculator.autoFit(1920, 1080, 400, 670)
        assertEquals(autoFit.left, crop.left, delta)
        assertEquals(autoFit.top, crop.top, delta)
        assertEquals(autoFit.right, crop.right, delta)
        assertEquals(autoFit.bottom, crop.bottom, delta)
    }

    @Test
    fun `crop and transform are inverse operations`() {
        val original = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, 2.5f, 37f, -12f)
        val (zoom, ox, oy) = EditorMath.transformForCrop(original, imageW, imageH, frameW, frameH)
        val roundTripped = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, zoom, ox, oy)
        assertEquals(original.left, roundTripped.left, delta)
        assertEquals(original.top, roundTripped.top, delta)
        assertEquals(original.right, roundTripped.right, delta)
        assertEquals(original.bottom, roundTripped.bottom, delta)
    }

    @Test
    fun `clamped offsets keep crop inside the image`() {
        // Try to shove the image far off-frame in every direction.
        for (rawX in listOf(-10_000f, 10_000f)) {
            for (rawY in listOf(-10_000f, 10_000f)) {
                val (ox, oy) = EditorMath.clampOffsets(
                    imageW, imageH, frameW, frameH, zoom = 2f, offsetX = rawX, offsetY = rawY,
                )
                val crop = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, 2f, ox, oy)
                assertTrue(crop.left >= -delta)
                assertTrue(crop.top >= -delta)
                assertTrue(crop.right <= 1f + delta)
                assertTrue(crop.bottom <= 1f + delta)
            }
        }
    }

    @Test
    fun `zoom 1 with no offset always covers frame exactly on the tight axis`() {
        val crop = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, 1f, 0f, 0f)
        // Wide image in a portrait frame: vertical extent is the full image.
        assertEquals(0f, crop.top, delta)
        assertEquals(1f, crop.bottom, delta)
    }

    @Test
    fun `higher zoom yields smaller crop region`() {
        val at1 = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, 1f, 0f, 0f)
        val at3 = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, 3f, 0f, 0f)
        assertTrue(at3.width < at1.width)
        assertTrue(at3.height < at1.height)
        // Zooming around center keeps the crop centered.
        assertEquals((at1.left + at1.right) / 2f, (at3.left + at3.right) / 2f, delta)
    }

    @Test
    fun `minZoom lets a wide image fit entirely in a portrait frame`() {
        // cover = 670/1080, contain = 400/1920 → minZoom = contain/cover.
        val expected = (400f / 1920f) / (670f / 1080f)
        assertEquals(expected, EditorMath.minZoom(imageW, imageH, frameW, frameH), delta)
        // An image matching the frame aspect has nothing to zoom out to.
        assertEquals(1f, EditorMath.minZoom(400f, 670f, frameW, frameH), delta)
    }

    @Test
    fun `at minZoom the whole image is visible with letterbox bars`() {
        val minZoom = EditorMath.minZoom(imageW, imageH, frameW, frameH)
        val crop = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, minZoom, 0f, 0f)
        // Full width shown exactly (contain is width-limited for this image)…
        assertEquals(0f, crop.left, delta)
        assertEquals(1f, crop.right, delta)
        // …with symmetric bars above and below.
        assertTrue(crop.top < 0f)
        assertTrue(crop.bottom > 1f)
        assertEquals(1f, crop.top + crop.bottom, delta)
    }

    @Test
    fun `zoomed-out crop round-trips through transformForCrop`() {
        val zoom = 0.5f.coerceAtLeast(EditorMath.minZoom(imageW, imageH, frameW, frameH))
        val original = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, zoom, 0f, 0f)
        val (z, ox, oy) = EditorMath.transformForCrop(original, imageW, imageH, frameW, frameH)
        val restored = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, z, ox, oy)
        assertEquals(original.left, restored.left, delta)
        assertEquals(original.top, restored.top, delta)
        assertEquals(original.right, restored.right, delta)
        assertEquals(original.bottom, restored.bottom, delta)
    }

    @Test
    fun `transformForCrop restores a saved off-center crop`() {
        val saved = NormalizedRect(0.6f, 0f, 0.6f + 0.31056f, 1f) // right-side slice
        val (zoom, ox, oy) = EditorMath.transformForCrop(saved, imageW, imageH, frameW, frameH)
        val restored = EditorMath.cropForTransform(imageW, imageH, frameW, frameH, zoom, ox, oy)
        assertEquals(saved.left, restored.left, delta)
        assertEquals(saved.right, restored.right, delta)
    }
}
