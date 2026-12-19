package dev.oblac.gart.pixels

import dev.oblac.gart.math.seededRandom
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContoursTest {

    private fun field(w: Int, h: Int, f: (Int, Int) -> Float) = FloatArray(w * h) { f(it % w, it / w) }

    private fun step(a: Point, b: Point) = hypot(b.x - a.x, b.y - a.y)

    // the area inside a closed line, plus when it runs clockwise on the screen
    private fun ContourLine.area() = points.indices.sumOf {
        val a = points[it]
        val b = points[(it + 1) % points.size]
        (a.x.toDouble() * b.y - b.x.toDouble() * a.y) / 2
    }

    private fun onRim(p: Point, w: Int, h: Int) = p.x == 0f || p.y == 0f || p.x == w - 1f || p.y == h - 1f

    @Test
    fun `a slope gives one straight line in the right place`() {
        val lines = contours(field(6, 5) { x, _ -> 2f * x }, 6, 4.5f)
        assertEquals(1, lines.size)
        assertFalse(lines[0].closed)
        assertEquals(5, lines[0].points.size)
        assertTrue(lines[0].points.all { it.x == 2.25f })
        assertEquals(setOf(0f, 1f, 2f, 3f, 4f), lines[0].points.map { it.y }.toSet())
    }

    @Test
    fun `a cone gives a circle`() {
        val line = contours(field(41, 41) { x, y -> hypot(x - 20f, y - 20f) }, 41, 12.3f).single()
        assertTrue(line.closed)
        assertTrue(line.points.all { step(it, Point(20f, 20f)) in 12.2f..12.4f })
        assertEquals(PI * 12.3 * 12.3, kotlin.math.abs(line.area()), 5.0)
    }

    @Test
    fun `the high side is on the right of the way it runs`() {
        // so round a hill it goes clockwise, round a hole the other way
        val hill = contours(field(21, 21) { x, y -> -hypot(x - 10f, y - 10f) }, 21, -5.5f).single()
        val hole = contours(field(21, 21) { x, y -> hypot(x - 10f, y - 10f) }, 21, 5.5f).single()
        assertTrue(hill.area() > 0)
        assertTrue(hole.area() < 0)
    }

    @Test
    fun `on wild data every crossing is used once and no line ends inside`() {
        val w = 60
        val h = 47
        val rnd = seededRandom(1)
        val f = FloatArray(w * h) { rnd.nextFloat() }
        val lines = contours(f, w, 0.5f)
        var crossings = 0
        for (y in 0 until h) for (x in 0 until w) {
            val high = f[y * w + x] >= 0.5f
            if (x < w - 1 && high != (f[y * w + x + 1] >= 0.5f)) crossings++
            if (y < h - 1 && high != (f[(y + 1) * w + x] >= 0.5f)) crossings++
        }
        assertEquals(crossings, lines.sumOf { it.points.size })
        for (l in lines) {
            if (!l.closed) assertTrue(onRim(l.points.first(), w, h) && onRim(l.points.last(), w, h))
            for ((a, b) in l.points.zipWithNext()) assertTrue(step(a, b) < 1.4143f)
        }
    }

    @Test
    fun `where two high corners face each other the mean decides if they join`() {
        val apart = contours(floatArrayOf(1f, 0f, 0f, 1f), 2, 0.6f)
        val joined = contours(floatArrayOf(1f, 0f, 0f, 1f), 2, 0.4f)
        fun cuts(l: List<ContourLine>, corner: Point) = l.any { line -> line.points.all { step(it, corner) < 0.7f } }
        assertEquals(2, apart.size)
        assertEquals(2, joined.size)
        assertTrue(cuts(apart, Point(0f, 0f)) && cuts(apart, Point(1f, 1f)))
        assertTrue(cuts(joined, Point(1f, 0f)) && cuts(joined, Point(0f, 1f)))
    }

    @Test
    fun `samples that are exactly on the level make no double points`() {
        val rnd = seededRandom(2)
        val f = FloatArray(50 * 50) { rnd.nextInt(4).toFloat() }
        for (level in listOf(1f, 2f, 3f)) for (close in listOf(false, true)) for (l in contours(f, 50, level, close = close)) {
            assertTrue(l.points.size >= if (l.closed) 3 else 2)
            assertTrue(l.points.zipWithNext().all { (a, b) -> a != b })
            if (l.closed) assertTrue(l.points.first() != l.points.last())
            assertTrue(l.points.all { it.x.isFinite() && it.y.isFinite() })
        }
    }

    @Test
    fun `close shuts the lines along the edge of the field`() {
        val slope = field(6, 5) { x, _ -> 2f * x }
        val l = contours(slope, 6, 4.5f, close = true).single()
        assertTrue(l.closed)
        assertEquals((5 - 2.25) * 4, l.area(), 1e-5)

        val full = contours(field(6, 5) { _, _ -> 1f }, 6, 0.5f, close = true).single()
        assertEquals(20.0, full.area(), 1e-5)

        val rnd = seededRandom(3)
        assertTrue(contours(FloatArray(40 * 40) { rnd.nextFloat() }, 40, 0.5f, close = true).all { it.closed })
    }

    @Test
    fun `area lays the corner samples on its corners`() {
        val slope = field(6, 5) { x, _ -> 2f * x }
        val l = contours(slope, 6, 5f, Rect.makeXYWH(100f, 50f, 500f, 200f)).single()
        assertTrue(l.points.all { it.x == 350f })
        assertEquals(50f to 250f, l.points.minOf { it.y } to l.points.maxOf { it.y })
    }

    @Test
    fun `a line stops at NaN, and infinity is just very high`() {
        val holed = field(9, 9) { x, y -> if (x == 4 && y == 4) Float.NaN else y.toFloat() }
        val lines = contours(holed, 9, 3.5f)
        assertEquals(2, lines.size)
        assertTrue(lines.flatMap { it.points }.all { it.y == 3.5f && (it.x <= 3f || it.x >= 5f) })

        val wall = field(6, 5) { x, _ -> if (x < 3) 0f else Float.POSITIVE_INFINITY }
        assertTrue(contours(wall, 6, 1f).single().points.all { it.x == 2f })
    }

    @Test
    fun `a level that the field does not reach gives nothing`() {
        val f = field(6, 5) { x, _ -> 2f * x }
        assertTrue(contours(f, 6, 99f).isEmpty())
        assertTrue(contours(f, 6, -1f).isEmpty())
    }

    @Test
    fun `the path of a loop is closed`() {
        val loop = contours(field(21, 21) { x, y -> hypot(x - 10f, y - 10f) }, 21, 5.5f).single()
        assertTrue(loop.toPath().isLastContourClosed)
        assertFalse(contours(field(6, 5) { x, _ -> 2f * x }, 6, 4.5f).single().toPath().isLastContourClosed)
    }

    @Test
    fun `bad input is refused`() {
        assertThrows<IllegalArgumentException> { contours(FloatArray(10), 3, 0.5f) }
        assertThrows<IllegalArgumentException> { contours(FloatArray(9), 0, 0.5f) }
        assertThrows<IllegalArgumentException> { contours(FloatArray(9), 3, Float.NaN) }
    }
}
