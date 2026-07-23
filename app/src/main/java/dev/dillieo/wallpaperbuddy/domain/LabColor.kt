package dev.dillieo.wallpaperbuddy.domain

/**
 * Converts sRGB colors (packed 0xAARRGGBB) to CIELab (D65 white point).
 *
 * Lab is perceptually near-uniform, so Euclidean distance in Lab is a good
 * proxy for "how different do these two colors look" — which is what the
 * color-contrast saliency term needs. Pure Kotlin, no Android types, so it
 * stays JVM-unit-testable like the rest of `domain`'s math.
 */
object LabColor {

    data class Lab(val l: Float, val a: Float, val b: Float)

    // D65 reference white.
    private const val XN = 0.95047f
    private const val YN = 1.0f
    private const val ZN = 1.08883f

    fun fromArgb(argb: Int): Lab {
        val r = toLinear(((argb shr 16) and 0xFF) / 255f)
        val g = toLinear(((argb shr 8) and 0xFF) / 255f)
        val b = toLinear((argb and 0xFF) / 255f)

        // Linear sRGB -> XYZ (D65), then normalized by the reference white.
        val x = (0.4124f * r + 0.3576f * g + 0.1805f * b) / XN
        val y = (0.2126f * r + 0.7152f * g + 0.0722f * b) / YN
        val z = (0.0193f * r + 0.1192f * g + 0.9505f * b) / ZN

        val fx = pivot(x)
        val fy = pivot(y)
        val fz = pivot(z)
        return Lab(
            l = 116f * fy - 16f,
            a = 500f * (fx - fy),
            b = 200f * (fy - fz),
        )
    }

    /** Inverse sRGB companding: gamma-encoded channel -> linear. */
    private fun toLinear(c: Float): Float =
        if (c <= 0.04045f) c / 12.92f
        else Math.pow(((c + 0.055) / 1.055), 2.4).toFloat()

    private fun pivot(t: Float): Float =
        if (t > 0.008856f) Math.cbrt(t.toDouble()).toFloat()
        else 7.787f * t + 16f / 116f
}
