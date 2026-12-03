package dev.oblac.gart.pixels

import org.jetbrains.skia.Point
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class ForEachPixelTest {

    private val w = 10
    private val h = 8

    private val rect = listOf(Point(2f, 2f), Point(6f, 2f), Point(6f, 5f), Point(2f, 5f))

    private fun pixelsOf(polygon: List<Point>): List<Int> {
        val out = ArrayList<Int>()
        forEachPixelInConvexPolygon(polygon, w, h) { out += it }
        return out
    }

    // the centre is on the same side of every edge
    private fun inside(polygon: List<Point>, p: Point): Boolean {
        val sides = polygon.indices.map { i ->
            val a = polygon[i]
            val b = polygon[(i + 1) % polygon.size]
            (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)
        }
        return sides.all { it > 0f } || sides.all { it < 0f }
    }

    @Test
    fun `a rectangle gives the pixels with their centres inside, row by row`() {
        val expected = (2..4).flatMap { y -> (2..5).map { x -> y * w + x } }
        assertEquals(expected, pixelsOf(rect))
    }

    @Test
    fun `a triangle gives the pixels with their centres inside, in both windings`() {
        val tri = listOf(Point(1.3f, 0.7f), Point(7.8f, 2.1f), Point(4.2f, 7.4f))
        val expected = (0 until w * h).filter { inside(tri, Point(it % w + 0.5f, it / w + 0.5f)) }
        assertEquals(expected, pixelsOf(tri))
        assertEquals(expected, pixelsOf(tri.reversed()))
    }

    @Test
    fun `pixels outside the grid are skipped`() {
        val corner = listOf(Point(-3f, -3f), Point(2f, -3f), Point(2f, 2f), Point(-3f, 2f))
        assertEquals(listOf(0, 1, w, w + 1), pixelsOf(corner))
        val right = listOf(Point(20f, 1f), Point(30f, 1f), Point(25f, 6f))
        assertEquals(emptyList<Int>(), pixelsOf(right))
        val below = listOf(Point(2f, 20f), Point(6f, 20f), Point(4f, 30f))
        assertEquals(emptyList<Int>(), pixelsOf(below))
    }

    @Test
    fun `a return from the action stops the walk`() {
        var seen = 0
        run {
            forEachPixelInConvexPolygon(rect, w, h) {
                seen++
                if (seen == 3) return@run
            }
        }
        assertEquals(3, seen)
    }
}
