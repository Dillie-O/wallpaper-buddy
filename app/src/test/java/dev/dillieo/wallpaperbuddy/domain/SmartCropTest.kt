package dev.dillieo.wallpaperbuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartCropTest {

    private val delta = 1e-4f

    // Lenovo Tab M9 portrait resolution — same fixture as CropCalculatorTest.
    private val frameW = 800
    private val frameH = 1340

    // Wide desktop wallpaper → horizontal slack (full height, slides left/right).
    private val wideImageW = 1920
    private val wideImageH = 1080

    // Tall image → vertical slack (full width, slides up/down).
    private val tallImageW = 800
    private val tallImageH = 3000

    private fun uniformGrid(width: Int, height: Int, value: Float = 0f) =
        SmartCrop.EnergyGrid(width, height, FloatArray(width * height) { value })

    @Test
    fun `zero energy matches plain autoFit exactly`() {
        val baseline = CropCalculator.autoFit(wideImageW, wideImageH, frameW, frameH)
        val result = SmartCrop.suggestCrop(
            uniformGrid(90, 10, 0f), wideImageW, wideImageH, frameW, frameH,
        )
        assertEquals(baseline, result)
    }

    @Test
    fun `uniform nonzero energy also matches plain autoFit`() {
        // No differential signal, not just "no energy" — same invariant either way.
        val baseline = CropCalculator.autoFit(wideImageW, wideImageH, frameW, frameH)
        val result = SmartCrop.suggestCrop(
            uniformGrid(90, 10, 5f), wideImageW, wideImageH, frameW, frameH,
        )
        assertEquals(baseline, result)
    }

    @Test
    fun `energy concentrated in left third shifts crop left`() {
        // baseline.width for this image+frame pair rounds to a 30-wide window
        // on a 90-wide grid; columns 0-29 are exactly the left third.
        val width = 90
        val values = FloatArray(width * 10)
        for (y in 0 until 10) for (x in 0 until 30) values[y * width + x] = 1f
        val result = SmartCrop.suggestCrop(
            SmartCrop.EnergyGrid(width, 10, values), wideImageW, wideImageH, frameW, frameH,
        )
        val baseline = CropCalculator.autoFit(wideImageW, wideImageH, frameW, frameH)
        assertEquals(0f, result.left, delta)
        assertEquals(baseline.width, result.width, delta)
        assertEquals(0f, result.top, delta)
        assertEquals(1f, result.bottom, delta)
    }

    @Test
    fun `energy concentrated in right third shifts crop right`() {
        val width = 90
        val values = FloatArray(width * 10)
        for (y in 0 until 10) for (x in 60 until 90) values[y * width + x] = 1f
        val result = SmartCrop.suggestCrop(
            SmartCrop.EnergyGrid(width, 10, values), wideImageW, wideImageH, frameW, frameH,
        )
        val baseline = CropCalculator.autoFit(wideImageW, wideImageH, frameW, frameH)
        assertEquals(60f / 90f, result.left, delta)
        assertEquals(baseline.width, result.width, delta)
    }

    @Test
    fun `broad edge texture is out-weighed by a nearer compact subject`() {
        // The Totoro case: a wide band of background texture (dense foliage) on
        // the right whose TOTAL energy (30 cols x 55 = 1650) exceeds a compact,
        // strongly-outlined subject center-left (15 cols x 100 = 1500). Without
        // the center bias the window slides onto the texture; with it, the
        // nearer subject wins and the crop frames the subject, not the edge.
        val width = 100
        val height = 10
        val values = FloatArray(width * height)
        for (y in 0 until height) {
            for (x in 20 until 35) values[y * width + x] = 10f   // subject cluster
            for (x in 70 until 100) values[y * width + x] = 5.5f // texture band
        }
        val result = SmartCrop.suggestCrop(
            SmartCrop.EnergyGrid(width, height, values), wideImageW, wideImageH, frameW, frameH,
        )
        val baseline = CropCalculator.autoFit(wideImageW, wideImageH, frameW, frameH)
        // Framed on the subject (left of centre), not dragged to the right band.
        assertTrue("expected crop on the subject, got left=${result.left}", result.left < baseline.left)
        assertTrue(result.left > 0.10f && result.left < 0.30f)
        assertTrue((result.left + result.width / 2f) < 0.5f)
        assertEquals(baseline.width, result.width, delta)
    }

    @Test
    fun `a strongly concentrated edge subject still wins despite the center bias`() {
        // The Nausicaä case: subject pinned to the far right over empty
        // background. The center bias is a tie-breaker, not a hard margin, so a
        // decisive concentration still pulls the crop to the edge.
        val width = 100
        val height = 10
        val values = FloatArray(width * height)
        for (y in 0 until height) for (x in 85 until 100) values[y * width + x] = 20f
        val result = SmartCrop.suggestCrop(
            SmartCrop.EnergyGrid(width, height, values), wideImageW, wideImageH, frameW, frameH,
        )
        val baseline = CropCalculator.autoFit(wideImageW, wideImageH, frameW, frameH)
        assertTrue("expected hard-right crop, got left=${result.left}", result.left > 0.5f)
        assertTrue(result.left > baseline.left)
    }

    @Test
    fun `energy concentrated at top shifts crop up on vertical-slack image`() {
        val height = 90
        val values = FloatArray(10 * height)
        for (y in 0 until 40) for (x in 0 until 10) values[y * 10 + x] = 1f
        val result = SmartCrop.suggestCrop(
            SmartCrop.EnergyGrid(10, height, values), tallImageW, tallImageH, frameW, frameH,
        )
        assertEquals(0f, result.top, delta)
        assertEquals(0f, result.left, delta)
        assertEquals(1f, result.right, delta)
    }

    @Test
    fun `energy concentrated at bottom shifts crop down on vertical-slack image`() {
        val height = 90
        val values = FloatArray(10 * height)
        for (y in 50 until 90) for (x in 0 until 10) values[y * 10 + x] = 1f
        val result = SmartCrop.suggestCrop(
            SmartCrop.EnergyGrid(10, height, values), tallImageW, tallImageH, frameW, frameH,
        )
        assertEquals(50f / 90f, result.top, delta)
    }

    @Test
    fun `aspect-matched image ignores energy entirely`() {
        // Exact 2x match of the frame aspect ratio, like CropCalculatorTest's
        // equivalent autoFit case — no axis has slack to search along.
        val values = FloatArray(50 * 50)
        values[0] = 1000f // concentrated spike, should be irrelevant
        val result = SmartCrop.suggestCrop(
            SmartCrop.EnergyGrid(50, 50, values), 1600, 2680, frameW, frameH,
        )
        assertEquals(NormalizedRect(0f, 0f, 1f, 1f), result)
    }

    @Test
    fun `tiny energy grid does not crash and preserves crop size`() {
        val baseline = CropCalculator.autoFit(wideImageW, wideImageH, frameW, frameH)
        val result = SmartCrop.suggestCrop(
            uniformGrid(2, 2, 1f), wideImageW, wideImageH, frameW, frameH,
        )
        assertEquals(baseline.width, result.width, delta)
        assertTrue(result.left >= 0f && result.left <= 1f)
    }

    @Test
    fun `equal-sum peaks resolve deterministically to the leftmost`() {
        // Two 20-wide blocks of equal total energy, symmetric around center,
        // neither of which is the center window itself.
        val width = 90
        val values = FloatArray(width * 10)
        for (y in 0 until 10) {
            values[y * width + 0] = 10f  // covered uniquely by window start=0
            values[y * width + 89] = 10f // covered uniquely by window start=60 (maxStart)
        }
        val result = SmartCrop.suggestCrop(
            SmartCrop.EnergyGrid(width, 10, values), wideImageW, wideImageH, frameW, frameH,
        )
        assertEquals(0f, result.left, delta)
    }
}
