package dev.dillieo.wallpaperbuddy.domain

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream

/**
 * Runs the real suggestion pipeline (energy → window search) on actual wallpaper
 * fixtures and asserts each one frames in the expected zone. This is the
 * regression guard that pins the algorithm's behavior on real images — the
 * synthetic [SmartCropTest] covers the search invariants, this covers "does it
 * actually frame these images right."
 *
 * The fixtures are pre-decoded raw ARGB dumps (`*.bin` in
 * `src/test/resources/wallpapers/`), read here with plain `java.io`. They are
 * generated offline from the source images because Android's `android.jar`
 * shadows the JDK and omits `java.awt`/`javax.imageio`, so an ImageIO decode
 * won't compile in a unit-test module. Regenerate with `GenFixtures.java` (see
 * the resources README) if the downscale or MAX_DIM ever changes.
 *
 * Dump format (big-endian): int origW, int origH, int w, int h, then w*h ARGB ints.
 */
class SmartCropRealImageTest {

    // Lenovo Tab M9 portrait frame.
    private val frameW = 800
    private val frameH = 1340

    /** The suggested crop's horizontal center (0 = left edge, 1 = right edge). */
    private fun cropCenter(resource: String): Float {
        val stream = javaClass.getResourceAsStream("/wallpapers/$resource")
            ?: error("Missing test fixture: /wallpapers/$resource")
        val (origW, origH, grid) = stream.use { readDump(it) }

        val crop = SmartCrop.suggestCrop(grid, origW, origH, frameW, frameH)
        return crop.left + crop.width / 2f
    }

    private data class Dump(val origW: Int, val origH: Int, val grid: SmartCrop.EnergyGrid)

    private fun readDump(input: java.io.InputStream): Dump {
        val din = DataInputStream(input.buffered())
        val origW = din.readInt()
        val origH = din.readInt()
        val w = din.readInt()
        val h = din.readInt()
        val pixels = IntArray(w * h) { din.readInt() }
        return Dump(origW, origH, EnergyAnalyzer.energyFromArgb(pixels, w, h))
    }

    @Test
    fun `totoro frames on the central subject, not the right-side foliage`() {
        val c = cropCenter("totoro.bin")
        assertTrue("expected center framing, got $c", c in 0.40f..0.60f)
    }

    @Test
    fun `nausicaa frames hard right on the character over empty background`() {
        val c = cropCenter("nausicaa.bin")
        assertTrue("expected right framing, got $c", c > 0.65f)
    }

    @Test
    fun `alita frames left on the high-contrast face`() {
        val c = cropCenter("alita.bin")
        assertTrue("expected left framing, got $c", c < 0.40f)
    }

    @Test
    fun `castle frames off-center, not jammed to an edge`() {
        val c = cropCenter("castle.bin")
        assertTrue("expected off-center framing, got $c", c in 0.35f..0.62f)
    }
}
