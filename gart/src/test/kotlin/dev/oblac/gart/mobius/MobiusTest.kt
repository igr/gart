package dev.oblac.gart.mobius

import dev.oblac.gart.gfx.Circle
import dev.oblac.gart.math.Complex
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MobiusTest {

    private val rim = Circle(400f, 300f, 250f)
    private val fractions = listOf(0 to 1, 1 to 1, 1 to 2, 1 to 3, 2 to 7, 3 to 10, 5 to 13, 1 to 15, 14 to 15, 21 to 55)

    private fun assertNear(a: Complex, b: Complex) = assertTrue((a - b).abs() < 1e-9, "$a is not $b")
    private fun gap(a: Circle, b: Circle) = hypot(a.x - b.x, a.y - b.y) - a.radius - b.radius

    @Test
    fun `maps can be joined and undone`() {
        val f = Mobius(Complex(1.0, 2.0), Complex(0.5, 0.0), Complex(0.0, 1.0), Complex(2.0, -1.0))
        val g = Mobius(Complex(0.3, 0.0), Complex(1.0, 1.0), Complex(1.0, 0.0), Complex(0.0, 0.7))
        val z = Complex(0.4, -0.9)
        assertNear(f(g(z)), (f * g)(z))
        assertNear(z, f.inverse()(f(z)))
        assertNear(Complex.ONE, f.a * f.d - f.b * f.c)
        assertThrows<IllegalArgumentException> { Mobius(Complex.ONE, Complex.ONE, Complex.ONE, Complex.ONE) }
    }

    @Test
    fun `the sink is where everything ends up`() {
        val f = Mobius(Complex(2.0, 0.5), Complex(0.5, 0.0), Complex(0.3, 0.1), Complex(0.4, 0.0))
        var z = Complex(-3.0, 1.0)
        repeat(200) { z = f(z) }
        assertNear(f.sink(), z)
        val line = Mobius(Complex(0.5, 0.0), Complex(1.0, 0.0), Complex.ZERO, Complex.ONE)
        assertNear(Complex(2.0, 0.0), line.sink())
    }

    @Test
    fun `0 over 1 is the gasket, where one over the radius is a whole number`() {
        val bends = mobiusLace(0, 1, Circle(0f, 0f, 1000f), 10f).map { 1000f / it.radius }
        assertTrue(bends.all { abs(it - it.roundToInt()) < 0.01f })
        assertEquals(listOf(2, 2, 3, 3, 6, 6, 6, 6), bends.take(8).map { it.roundToInt() })
    }

    @Test
    fun `circles stay in the rim and never overlap`() {
        for ((p, q) in fractions) {
            val all = mobiusLace(p, q, rim, 2f)
            assertTrue(all.size > 100, "$p/$q has ${all.size}")
            for (c in all) assertTrue(hypot(c.x - rim.x, c.y - rim.y) + c.radius < rim.radius + 0.01f, "$p/$q $c")
            for (i in all.indices) for (j in 0 until i) assertTrue(gap(all[i], all[j]) > -0.01f, "$p/$q ${all[i]} ${all[j]}")
        }
    }

    @Test
    fun `no circle is missing`() {
        // look much further, over circles a third as big as it does by itself
        for ((p, q) in fractions) assertEquals(laceRings(p, q, 1 / 150.0, 0.03).size, mobiusLace(p, q, rim, rim.radius / 150).size, "$p/$q")
    }

    @Test
    fun `every circle touches another one`() {
        for ((p, q) in fractions) {
            val all = mobiusLace(p, q, rim, 1f)
            for (c in all.take(60)) assertTrue(all.any { it !== c && abs(gap(it, c)) < 0.01f }, "$p/$q $c")
        }
    }

    @Test
    fun `the other fraction up to 1 is the mirror image`() {
        val a = mobiusLace(2, 7, rim, 4f)
        val b = mobiusLace(5, 7, rim, 4f)
        assertEquals(a.size, b.size)
        for (c in a) assertTrue(b.any { hypot(it.x - c.x, it.y - (2 * rim.y - c.y)) < 0.01f && abs(it.radius - c.radius) < 0.01f }, "$c")
    }

    @Test
    fun `the biggest come first and none is too small`() {
        val all = mobiusLace(3, 10, rim, 3f).map { it.radius }
        assertEquals(all.sortedDescending(), all)
        assertTrue(all.last() >= 3f)
    }

    @Test
    fun `a line is closed, has no jumps and fits the area`() {
        val area = Rect.makeXYWH(50f, 20f, 600f, 500f)
        for ((ta, tb) in listOf(Pair(Complex(1.87, 0.1), Complex(1.87, -0.1)), Pair(Complex(1.91, 0.05), Complex(1.91, 0.05)), Pair(Complex(2.2, 0.0), Complex(2.2, 0.0)))) {
            val line = assertNotNull(mobiusLine(ta, tb, area, 2f), "$ta $tb")
            for (i in line.indices) {
                val a = line[i]
                val b = line[(i + 1) % line.size]
                assertTrue(hypot(b.x - a.x, b.y - a.y) < 4.01f, "$ta $tb at $a")
            }
            assertEquals(1f, maxOf((line.maxOf { it.x } - line.minOf { it.x }) / area.width, (line.maxOf { it.y } - line.minOf { it.y }) / area.height), 1e-4f)
            assertEquals(350f, (line.minOf { it.x } + line.maxOf { it.x }) / 2, 0.01f)
            assertEquals(270f, (line.minOf { it.y } + line.maxOf { it.y }) / 2, 0.01f)
        }
    }

    @Test
    fun `finer detail runs along the same line`() {
        val area = Rect.makeWH(500f, 500f)
        val ta = Complex(1.91, 0.05)
        val rough = assertNotNull(mobiusLine(ta, ta, area, 4f))
        val fine = assertNotNull(mobiusLine(ta, ta, area, 1f))
        assertTrue(fine.size > 3 * rough.size)
        for (p in rough.filterIndexed { i, _ -> i % 50 == 0 }) assertTrue(fine.minOf { q: Point -> hypot(p.x - q.x, p.y - q.y) } < 4f)
    }

    @Test
    fun `little patience does not hurt a line that settles, however fine it is`() {
        val ta = Complex(1.91, 0.05)
        val line = assertNotNull(mobiusLine(ta, ta, Rect.makeWH(2000f, 2000f), 1f, patience = 60_000))
        assertTrue(line.size > 50_000)
    }

    @Test
    fun `a pair that never settles gives null`() {
        assertNull(mobiusLine(Complex(1.2, 0.3), Complex(1.3, 0.1), Rect.makeWH(500f, 500f), patience = 200_000))
    }

    @Test
    fun `bad input is refused`() {
        assertThrows<IllegalArgumentException> { mobiusLace(2, 4, rim) }
        assertThrows<IllegalArgumentException> { mobiusLace(3, 2, rim) }
        assertThrows<IllegalArgumentException> { mobiusLace(1, 0, rim) }
        assertThrows<IllegalArgumentException> { mobiusLace(1, 2, rim, 0f) }
        assertThrows<IllegalArgumentException> { mobiusLine(Complex.real(2.2), Complex.real(2.2), Rect.makeWH(0f, 10f)) }
    }
}
