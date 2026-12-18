package dev.oblac.gart.pixels

import org.jetbrains.skia.Point
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SampleFieldTest {

    private val w = 8
    private val h = 6
    private val field = FloatArray(w * h) { (it * 37 % 11).toFloat() }

    @Test
    fun `a point on a whole pixel gives that pixel`() {
        for (y in 0 until h) for (x in 0 until w) {
            assertEquals(field[y * w + x], sampleField(field, w, x.toFloat(), y.toFloat()))
        }
    }

    @Test
    fun `a slope is read exactly between pixels`() {
        val slope = FloatArray(w * h) { 2f * (it % w) + 3f * (it / w) }
        assertEquals(2f * 3.25f + 3f * 2.5f, sampleField(slope, w, 3.25f, 2.5f), 1e-5f)
    }

    @Test
    fun `it weighs the pixels the way splat shares them`() {
        val shares = FloatArray(w * h)
        splat(shares, w, 3.2f, 2.7f, 1f)
        val expected = field.indices.sumOf { (field[it] * shares[it]).toDouble() }.toFloat()
        assertEquals(expected, sampleField(field, w, 3.2f, 2.7f), 1e-5f)
    }

    @Test
    fun `off the field it reads the nearest edge`() {
        assertEquals(field[2 * w], sampleField(field, w, -5f, 2f))
        assertEquals(field[2 * w + w - 1], sampleField(field, w, w + 5f, 2f))
        assertEquals(field.first(), sampleField(field, w, -1f, -1f))
        assertEquals(field.last(), sampleField(field, w, w + 1f, h + 1f))
    }

    @Test
    fun `a point gives the same as its x and y, and NaN gives NaN`() {
        assertEquals(sampleField(field, w, 3.25f, 2.5f), sampleField(field, w, Point(3.25f, 2.5f)))
        assertTrue(sampleField(field, w, Float.NaN, 2f).isNaN())
        assertTrue(sampleField(field, w, 2f, Float.NaN).isNaN())
    }
}
