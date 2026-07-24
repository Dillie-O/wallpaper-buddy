package dev.dillieo.wallpaperbuddy.domain

import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/**
 * Runs the real suggestion pipeline (energy → window search) on actual wallpaper
 * fixtures decoded on the JVM, and asserts each one frames in the expected zone.
 * This is the regression guard that pins the algorithm's behavior on real images
 * — the synthetic [SmartCropTest] covers the search invariants, this covers
 * "does it actually frame these images right." Fixtures live in
 * `src/test/resources/wallpapers/`.
 */
class SmartCropRealImageTest {

    // Lenovo Tab M9 portrait frame; MAX_DIM mirrors EnergyAnalyzer.
    private val frameW = 800
    private val frameH = 1340
    private val maxDim = 160

    /** The suggested crop's horizontal center (0 = left edge, 1 = right edge). */
    private fun cropCenter(resource: String): Float {
        val img = javaClass.getResourceAsStream("/wallpapers/$resource")
            ?.use { ImageIO.read(it) }
            ?: error("Missing test fixture: /wallpapers/$resource")

        var sample = 1
        while (img.width / (sample * 2) >= maxDim || img.height / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val w = img.width / sample
        val h = img.height / sample
        val pixels = areaDownscale(img, w, h)

        val grid = EnergyAnalyzer.energyFromArgb(pixels, w, h)
        val crop = SmartCrop.suggestCrop(grid, img.width, img.height, frameW, frameH)
        return crop.left + crop.width / 2f
    }

    /** Box-average downscale to (w, h) — a faithful, deterministic stand-in for the device decode. */
    private fun areaDownscale(img: BufferedImage, w: Int, h: Int): IntArray {
        val srcW = img.width
        val srcH = img.height
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val sy0 = y * srcH / h
            val sy1 = maxOf(sy0 + 1, (y + 1) * srcH / h)
            for (x in 0 until w) {
                val sx0 = x * srcW / w
                val sx1 = maxOf(sx0 + 1, (x + 1) * srcW / w)
                var r = 0L; var g = 0L; var b = 0L; var n = 0L
                for (sy in sy0 until sy1) for (sx in sx0 until sx1) {
                    val p = img.getRGB(sx, sy)
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                    n++
                }
                out[y * w + x] = (0xFF shl 24) or
                    (((r / n).toInt()) shl 16) or (((g / n).toInt()) shl 8) or (b / n).toInt()
            }
        }
        return out
    }

    @Test
    fun `totoro frames on the central subject, not the right-side foliage`() {
        val c = cropCenter("totoro.jpg")
        assertTrue("expected center framing, got $c", c in 0.40f..0.60f)
    }

    @Test
    fun `nausicaa frames hard right on the character over empty background`() {
        val c = cropCenter("nausicaa.jpg")
        assertTrue("expected right framing, got $c", c > 0.65f)
    }

    @Test
    fun `alita frames left on the high-contrast face`() {
        val c = cropCenter("alita.png")
        assertTrue("expected left framing, got $c", c < 0.40f)
    }

    @Test
    fun `castle frames off-center, not jammed to an edge`() {
        val c = cropCenter("castle.png")
        assertTrue("expected off-center framing, got $c", c in 0.35f..0.62f)
    }
}
