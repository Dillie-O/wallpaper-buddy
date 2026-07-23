package dev.dillieo.wallpaperbuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** Sanity checks for the sRGB→CIELab conversion against known reference values. */
class LabColorTest {

    @Test
    fun `white maps to L100 neutral`() {
        val lab = LabColor.fromArgb(0xFFFFFFFF.toInt())
        assertEquals(100f, lab.l, 0.5f)
        assertEquals(0f, lab.a, 0.5f)
        assertEquals(0f, lab.b, 0.5f)
    }

    @Test
    fun `black maps to L0 neutral`() {
        val lab = LabColor.fromArgb(0xFF000000.toInt())
        assertEquals(0f, lab.l, 0.5f)
        assertEquals(0f, lab.a, 0.5f)
        assertEquals(0f, lab.b, 0.5f)
    }

    @Test
    fun `mid gray is neutral around L54`() {
        val lab = LabColor.fromArgb(0xFF808080.toInt())
        assertEquals(53.6f, lab.l, 1.0f)
        assertEquals(0f, lab.a, 0.5f)
        assertEquals(0f, lab.b, 0.5f)
    }

    @Test
    fun `pure red matches its known Lab`() {
        val lab = LabColor.fromArgb(0xFFFF0000.toInt())
        assertEquals(53.24f, lab.l, 1.0f)
        assertEquals(80.09f, lab.a, 1.5f)
        assertEquals(67.20f, lab.b, 1.5f)
    }

    @Test
    fun `alpha byte is ignored`() {
        assertEquals(
            LabColor.fromArgb(0xFF3366CC.toInt()),
            LabColor.fromArgb(0x003366CC),
        )
    }
}
