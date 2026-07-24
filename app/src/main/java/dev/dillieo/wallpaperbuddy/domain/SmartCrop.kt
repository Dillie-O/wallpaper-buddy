package dev.dillieo.wallpaperbuddy.domain

/**
 * Suggests a crop position that favors visually "busy" regions of an image
 * over blind centering, without changing the zoom level that
 * [CropCalculator.autoFit] already picked. Pure Kotlin — no Android/Bitmap
 * dependency — so it stays JVM-unit-testable; [EnergyAnalyzer] supplies the
 * [SmartCrop.EnergyGrid] from a real decoded image.
 */
object SmartCrop {

    /**
     * Identifies the current suggestion algorithm (energy metric + search).
     * Cached suggestions store the version they were computed with; when this
     * value changes, stale suggestions are recomputed instead of being served
     * forever. **Bump this whenever a change alters the suggested crop output**
     * (e.g. the v0.3.1 squaring and v0.3.2 center bias) so existing libraries
     * pick up the new framing.
     */
    const val ALGORITHM_VERSION = 2

    /**
     * How strongly the search prefers central window positions. Applied as a
     * multiplier on each window's energy (1.0 at the center of travel, down to
     * `1 - CENTER_BIAS_STRENGTH` at either end), so an off-center window must
     * carry meaningfully more energy to win. This keeps a broad band of
     * background texture at an edge (e.g. dense foliage) from out-voting a
     * compact subject nearer the middle, while a strong, isolated concentration
     * over empty background still wins outright. 0f would reproduce the plain
     * maximize-energy behavior. Calibrated against the synthetic scenarios in
     * SmartCropTest.
     */
    private const val CENTER_BIAS_STRENGTH = 0.35f

    /** A coarse per-pixel "how much visual detail is here" grid, row-major. */
    data class EnergyGrid(val width: Int, val height: Int, val values: FloatArray)

    /**
     * Same crop *size* as [CropCalculator.autoFit] (position-only suggestion),
     * but slid along whichever axis has slack to sit over the highest-energy
     * region instead of dead center. Falls back to the plain centered result
     * when there's no slack to search, or when [energy] contains no signal
     * (a uniform/flat image) — this equivalence is a deliberate invariant,
     * not an incidental fallthrough.
     */
    fun suggestCrop(
        energy: EnergyGrid,
        imageWidth: Int,
        imageHeight: Int,
        frameWidth: Int,
        frameHeight: Int,
    ): NormalizedRect {
        require(energy.width > 0 && energy.height > 0) { "energy grid dimensions must be positive" }

        val baseline = CropCalculator.autoFit(imageWidth, imageHeight, frameWidth, frameHeight)
        val noSlack = baseline.width >= 0.999f && baseline.height >= 0.999f
        if (noSlack) return baseline

        val profile = if (baseline.width < 1f) columnSums(energy) else rowSums(energy)
        if (isFlat(profile)) {
            // No differential signal (uniform or all-zero energy): a grid-cell
            // window search can only approximate autoFit's continuous center,
            // not reproduce it exactly, so short-circuit instead of drifting.
            return baseline
        }

        val result = if (baseline.width < 1f) {
            // Horizontal slack: full height already, slide left/right.
            val windowPx = windowSizePx(baseline.width, energy.width)
            val start = bestWindowStart(profile, windowPx)
            val left = start.toFloat() / energy.width
            NormalizedRect(left, baseline.top, left + baseline.width, baseline.bottom)
        } else {
            // Vertical slack: full width already, slide up/down.
            val windowPx = windowSizePx(baseline.height, energy.height)
            val start = bestWindowStart(profile, windowPx)
            val top = start.toFloat() / energy.height
            NormalizedRect(baseline.left, top, baseline.right, top + baseline.height)
        }

        return CropCalculator.ensureValid(result)
    }

    private fun windowSizePx(visibleFraction: Float, gridDim: Int): Int =
        Math.round(visibleFraction * gridDim).coerceIn(1, gridDim)

    /** True when every entry is equal (no differential signal to bias toward). */
    private fun isFlat(profile: FloatArray): Boolean {
        if (profile.size <= 1) return true
        val first = profile[0]
        for (v in profile) if (v != first) return false
        return true
    }

    private fun columnSums(energy: EnergyGrid): FloatArray {
        val sums = FloatArray(energy.width)
        for (y in 0 until energy.height) {
            val rowStart = y * energy.width
            for (x in 0 until energy.width) {
                sums[x] += energy.values[rowStart + x]
            }
        }
        return sums
    }

    private fun rowSums(energy: EnergyGrid): FloatArray {
        val sums = FloatArray(energy.height)
        for (y in 0 until energy.height) {
            var sum = 0f
            val rowStart = y * energy.width
            for (x in 0 until energy.width) {
                sum += energy.values[rowStart + x]
            }
            sums[y] = sum
        }
        return sums
    }

    /**
     * Slides a window of [windowPx] across [profile], returning the start
     * position with the greatest *centrality-weighted* sum (see
     * [CENTER_BIAS_STRENGTH]). Ties (including an all-zero/uniform profile)
     * resolve to the centered position — the same spot [CropCalculator.autoFit]
     * would already pick — because the center start carries the highest weight
     * and is seeded as the initial best; other positions replace it only on a
     * strictly greater weighted score, scanned left/top to right/bottom for
     * determinism.
     */
    private fun bestWindowStart(profile: FloatArray, windowPx: Int): Int {
        val maxStart = (profile.size - windowPx).coerceAtLeast(0)
        if (maxStart == 0) return 0

        val prefix = FloatArray(profile.size + 1)
        for (i in profile.indices) prefix[i + 1] = prefix[i] + profile[i]

        val centerStart = maxStart / 2
        var bestStart = centerStart
        var bestScore = (prefix[centerStart + windowPx] - prefix[centerStart]) * centrality(centerStart, maxStart)
        for (start in 0..maxStart) {
            val energy = prefix[start + windowPx] - prefix[start]
            val score = energy * centrality(start, maxStart)
            if (score > bestScore) {
                bestScore = score
                bestStart = start
            }
        }
        return bestStart
    }

    /** 1.0 at the center of the travel range, `1 - CENTER_BIAS_STRENGTH` at the ends. */
    private fun centrality(start: Int, maxStart: Int): Float {
        if (maxStart == 0) return 1f
        val offFromCenter = Math.abs(2 * start - maxStart).toFloat() / maxStart
        return 1f - CENTER_BIAS_STRENGTH * offFromCenter
    }
}
