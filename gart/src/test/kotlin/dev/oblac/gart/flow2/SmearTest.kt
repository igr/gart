package dev.oblac.gart.flow2

import dev.oblac.gart.Dimension
import dev.oblac.gart.math.seededRandom
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SmearTest {

    private val right = VectorField { _, _, out -> out.set(3f, 0f) }
    private val w = 40
    private val h = 30
    private val wild = seededRandom(1).let { rnd -> FloatArray(w * h) { rnd.nextFloat() } }

    @Test
    fun `a value becomes the weighted mean along the flow`() {
        val res = right.smear(wild, w, reach = 3f)
        val y = 12
        val x = 20
        val shares = mapOf(0 to 1f, 1 to 0.75f, 2 to 0.5f, 3 to 0.25f)
        var sum = 0f
        var all = 0f
        for (dx in -3..3) {
            val share = shares.getValue(abs(dx))
            sum += wild[y * w + x + dx] * share
            all += share
        }
        assertEquals(sum / all, res[y * w + x], 1e-5f)
    }

    @Test
    fun `at the edge it takes only what is on the page`() {
        val res = right.smear(wild, w, reach = 2f)
        val row = 5 * w
        assertEquals((wild[row] + wild[row + 1] * 2 / 3 + wild[row + 2] / 3) / 2f, res[row], 1e-5f)
    }

    @Test
    fun `a flat field stays flat, and where nothing flows nothing changes`() {
        assertTrue(right.smear(FloatArray(w * h) { 7f }, w, reach = 9f).all { abs(it - 7f) < 1e-5f })
        val still = VectorField { _, _, out -> out.set(0f, 0f) }
        assertContentEquals(wild, still.smear(wild, w, reach = 9f))
    }

    @Test
    fun `rings stay rings in a whirl`() {
        val n = 101
        val rings = FloatArray(n * n) { hypot(it % n - 50f, it / n - 50f) }
        val res = VectorField.vortex(50f, 50f).smear(rings, n, reach = 40f)
        for (i in res.indices) if (rings[i] in 4f..48f) assertEquals(rings[i], res[i], 0.1f)
    }

    @Test
    fun `a NaN is left out`() {
        val holed = FloatArray(w * h) { 2f }
        holed[10 * w + 10] = Float.NaN
        val res = right.smear(holed, w, reach = 5f)
        assertTrue(res.all { it == 2f })
    }

    @Test
    fun `noise turns into streaks along the flow`() {
        val d = Dimension(200, 150)
        val res = right.smear(d, seed = 1, reach = 25f)
        assertEquals(d.w * d.h, res.size)
        assertTrue(res.all { it in 0f..1f })
        assertEquals(0.5, res.average(), 0.02)
        fun jump(dx: Int, dy: Int): Double {
            var sum = 0.0
            for (y in 0 until d.h - 1) for (x in 0 until d.w - 1) sum += abs(res[y * d.w + x] - res[(y + dy) * d.w + x + dx])
            return sum
        }
        assertTrue(jump(0, 1) > 5 * jump(1, 0))
    }

    @Test
    fun `the edge of the page is as lively as the middle`() {
        // the noise goes on off the page. without that the walks at the edge are shorter and the grain is stronger there
        val d = Dimension(300, 300)
        val res = right.smear(d, seed = 2, reach = 40f)
        fun spread(x: Int) = (0 until d.h).map { res[it * d.w + x].toDouble() }.let { c -> c.sumOf { (it - c.average()) * (it - c.average()) } / c.size }
        val rim = ((0..9) + (290..299)).map { spread(it) }.average()
        val middle = (100..199).map { spread(it) }.average()
        assertEquals(1.0, rim / middle, 0.25)
    }

    @Test
    fun `the same seed gives the same grain, another seed another one`() {
        val d = Dimension(60, 60)
        assertContentEquals(right.smear(d, 5, 10f), right.smear(d, 5, 10f))
        assertFalse(right.smear(d, 5, 10f).contentEquals(right.smear(d, 6, 10f)))
    }

    @Test
    fun `scaled with the page it is the same picture`() {
        fun whirls(k: Float) = VectorField.vortex(70f * k, 50f * k) + VectorField.vortex(20f * k, 90f * k, spin = -0.7f)
        val small = whirls(1f).smear(Dimension(120, 120), seed = 3, reach = 20f, grain = 2f)
        val big = whirls(3f).smear(Dimension(360, 360), seed = 3, reach = 60f, grain = 6f, step = 3f)
        for (y in 0 until 120) for (x in 0 until 120) assertEquals(small[y * 120 + x], big[3 * y * 360 + 3 * x], 0.05f)
    }

    @Test
    fun `bad input is refused`() {
        val d = Dimension(10, 10)
        assertThrows<IllegalArgumentException> { right.smear(d, 1, reach = 5f, grain = 0f) }
        assertThrows<IllegalArgumentException> { right.smear(d, 1, reach = 5f, step = 0f) }
        assertThrows<IllegalArgumentException> { right.smear(d, 1, reach = 0.5f) }
        assertThrows<IllegalArgumentException> { right.smear(FloatArray(11), 5, reach = 5f) }
    }
}
