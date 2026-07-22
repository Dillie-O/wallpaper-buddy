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
