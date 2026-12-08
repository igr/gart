package dev.oblac.gart.pixels

import dev.oblac.gart.gfx.toPath
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Point
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StrokeFieldTest {

    private val w = 64
    private val h = 48

    @Test
    fun `a level stroke covers its width and across goes from edge to edge`() {
        val f = StrokeField(w, h)
        f.add(listOf(Point(10f, 24.5f), Point(50f, 24.5f)), 8f)
        val x = 30
        assertEquals(-1, f.stroke[10 * w + x])
        assertEquals(0f, f.cover[10 * w + x])
        for (y in 21..27) {
            assertEquals(0, f.stroke[y * w + x], "row $y")
            assertEquals(1f, f.cover[y * w + x], "row $y")
            assertEquals((y - 24) / 4f, f.across[y * w + x], 1e-5f, "row $y")
        }
        // the centre of an edge row is on the edge of the stroke, so the row is half in
        assertEquals(0.5f, f.cover[20 * w + x], 1e-5f)
        assertEquals(0.5f, f.cover[28 * w + x], 1e-5f)
    }

    @Test
    fun `a later stroke takes the pixels of the crossing`() {
        val f = StrokeField(w, h)
        val first = f.add(listOf(Point(10f, 24f), Point(50f, 24f)), 6f)
        val second = f.add(listOf(Point(30f, 5f), Point(30f, 40f)), 6f)
        assertEquals(0, first)
        assertEquals(1, second)
        assertEquals(2, f.strokes)
        assertEquals(1, f.stroke[24 * w + 30])
        assertEquals(0, f.stroke[24 * w + 15])
    }

    @Test
    fun `a joint between two segments leaves no notch`() {
        val f = StrokeField(w, h)
        f.add(listOf(Point(10f, 24f), Point(30f, 24f), Point(50f, 24f)), 8f)
        for (x in 27..33) {
            assertEquals(1f, f.cover[24 * w + x], "col $x")
            assertEquals(0.125f, f.across[24 * w + x], 1e-5f, "col $x")
        }
    }

    @Test
    fun `along is the length from the start of the stroke`() {
        val f = StrokeField(w, h)
        f.add(listOf(Point(10f, 10f), Point(40f, 10f), Point(40f, 40f)), 6f)
        assertEquals(10.5f, f.along[10 * w + 20], 1e-4f)
        assertEquals(30f + 15.5f, f.along[25 * w + 40], 1e-4f) // 30 px of the first segment, then down
        assertEquals(0f, f.along[10 * w + 8]) // before the start it stays at the start
    }

    @Test
    fun `a path of straight lines gives the same field as its points`() {
        val line = listOf(Point(8f, 8f), Point(40f, 12f), Point(52f, 40f))
        val a = StrokeField(w, h)
        a.add(line, 5f)
        val b = StrokeField(w, h)
        b.add(line.toPath(), 5f)
        assertTrue(a.stroke.contentEquals(b.stroke))
        assertTrue(a.part.contentEquals(b.part))
        assertTrue(a.along.contentEquals(b.along))
        assertTrue(a.across.contentEquals(b.across))
        assertTrue(a.cover.contentEquals(b.cover))
    }

    @Test
    fun `each contour of a path is one stroke`() {
        val f = StrokeField(w, h)
        f.add(PathBuilder().moveTo(5f, 10f).lineTo(40f, 10f).moveTo(5f, 30f).lineTo(40f, 30f).detach(), 4f)
        assertEquals(2, f.strokes)
        assertEquals(0, f.stroke[10 * w + 20])
        assertEquals(1, f.stroke[30 * w + 20])
    }

    @Test
    fun `a curve is cut into short steps`() {
        val f = StrokeField(w, h)
        f.add(PathBuilder().moveTo(8f, 40f).quadTo(32f, -8f, 56f, 40f).detach(), 6f)
        assertEquals(1, f.strokes)
        // the top of the curve is at (32, 16)
        assertEquals(0, f.stroke[16 * w + 32])
        assertTrue(abs(f.across[16 * w + 32]) < 0.3f)
        assertEquals(-1, f.stroke[4 * w + 32]) // the control point is not on the stroke
        assertTrue(f.part.max() > 40, "about one part a pixel")
    }
}
