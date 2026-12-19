package dev.oblac.gart.tiling

import dev.oblac.gart.gfx.center
import dev.oblac.gart.math.seededRandom
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MultigridTest {

    private val area = Rect.makeXYWH(100f, 50f, 400f, 300f)

    // Point.distanceTo is a fast square root, 0.03% off
    private fun Point.to(p: Point) = hypot(p.x - x, p.y - y)

    // how far p is inside the tile, in px. negative is outside
    private fun depth(tile: Rhomb, p: Point): Double {
        val c = tile.shape.points()
        val sides = c.indices.map { i ->
            val a = c[i]
            val b = c[(i + 1) % 4]
            ((b.x - a.x).toDouble() * (p.y - a.y) - (b.y - a.y).toDouble() * (p.x - a.x)) / a.to(b)
        }
        return maxOf(sides.min(), -sides.max())
    }

    private fun assertCovers(tiles: List<Rhomb>, what: String) {
        val rnd = seededRandom(1)
        repeat(400) {
            val p = Point(area.left + rnd.nextFloat() * area.width, area.top + rnd.nextFloat() * area.height)
            val depths = tiles.map { depth(it, p) }
            // on an edge the float corners cannot tell which tile it is
            if (depths.none { abs(it) < 0.01 }) assertEquals(1, depths.count { it > 0 }, "$what at $p")
        }
    }

    @Test
    fun `each point of the area is in exactly one tile`() {
        for (sets in listOf(3, 4, 5, 6, 7, 8, 9, 12, 16, 27)) {
            assertCovers(Multigrid.centered(sets).tiles(area, 20f), "centered $sets")
            assertCovers(Multigrid.random(sets, seededRandom(sets)).tiles(area, 20f), "random $sets")
        }
    }

    @Test
    fun `it covers the area wherever the middle is`() {
        for (middle in listOf(Point(100f, 50f), Point(480f, 60f), Point(-300f, 900f))) {
            assertCovers(Multigrid.centered(7).tiles(area, 20f, middle), "middle $middle")
        }
    }

    @Test
    fun `all tiles touch the area`() {
        for (t in Multigrid.centered(5).tiles(area, 20f)) {
            val c = t.shape.points()
            assertTrue(c.maxOf { it.x } >= area.left && c.minOf { it.x } <= area.right)
            assertTrue(c.maxOf { it.y } >= area.top && c.minOf { it.y } <= area.bottom)
        }
    }

    @Test
    fun `sides are one edge long and the rank gives the narrow angle`() {
        for (sets in 3..10) {
            val grid = Multigrid.centered(sets)
            val tiles = grid.tiles(area, 20f)
            assertEquals((0 until grid.shapes).toSet(), tiles.map { it.rank }.toSet(), "$sets sets")
            for (t in tiles) {
                val (a, b, c, d) = t.shape.points()
                for (side in listOf(a.to(b), b.to(c), c.to(d), d.to(a))) assertEquals(20f, side, 1e-3f)
                val height = abs((b.x - a.x) * (d.y - a.y) - (b.y - a.y) * (d.x - a.x)) / 400.0
                assertEquals(sin((t.rank + 1) * PI / sets), height, 1e-4)
            }
        }
    }

    @Test
    fun `along is the long way through a tile, and the same way for all squares that stand alike`() {
        for (t in Multigrid.centered(9).tiles(area, 20f)) {
            val (a, b, c, d) = t.shape.points()
            val long = if (a.to(c) > b.to(d)) Point(c.x - a.x, c.y - a.y) else Point(d.x - b.x, d.y - b.y)
            assertEquals(1f, t.along.length(), 1e-5f)
            assertEquals(0f, t.along.x * long.y - t.along.y * long.x, 1e-3f)
        }
        val squares = Multigrid.centered(4).tiles(area, 20f).filter { it.rank == 1 }
        assertEquals(2, squares.map { it.along }.toSet().size)
    }

    @Test
    fun `centered looks the same when you turn it`() {
        val middle = area.center()
        for ((sets, turns) in listOf(4 to 8, 5 to 5, 7 to 14, 9 to 18)) {
            val near = Multigrid.centered(sets).tiles(area, 20f).map { it.shape.center() }.filter { it.to(middle) < 140f }
            val a = 2 * PI / turns
            for (p in near) {
                val x = p.x - middle.x
                val y = p.y - middle.y
                val q = Point((middle.x + x * cos(a) - y * sin(a)).toFloat(), (middle.y + x * sin(a) + y * cos(a)).toFloat())
                assertTrue(near.any { it.to(q) < 0.01f } || q.to(middle) > 139.9f, "$sets sets, tile at $p")
            }
        }
    }

    @Test
    fun `a push of one whole step brings the same tiling back`() {
        fun spots(g: Multigrid) = g.tiles(area, 20f).map { t -> t.shape.center().let { (it.x * 10).roundToInt() to (it.y * 10).roundToInt() } }.toSet()
        val grid = Multigrid.random(7, seededRandom(3))
        val on = Multigrid(7, grid.push.mapIndexed { i, p -> if (i == 2) p + 1 else p })
        val half = Multigrid(7, grid.push.mapIndexed { i, p -> if (i == 2) p + 0.5 else p })
        val all = spots(grid)
        fun missing(other: Set<Pair<Int, Int>>) = all.count { (x, y) -> (-1..1).none { dx -> (-1..1).any { dy -> (x + dx to y + dy) in other } } }
        assertEquals(0, missing(spots(on)))
        assertTrue(missing(spots(half)) > all.size / 10)
    }

    @Test
    fun `5 sets are penrose, centered and random`() {
        for (g in listOf(Multigrid.centered(5), Multigrid.random(5, seededRandom(1)), Multigrid.random(5, seededRandom(2)))) {
            val sum = g.push.sum()
            assertEquals(Math.rint(sum), sum, 1e-12)
            // golden ratio of fat ones to one thin one
            val tiles = g.tiles(area, 4f)
            assertEquals(1.618, tiles.count { it.rank == 1 }.toDouble() / tiles.count { it.rank == 0 }, 0.03)
        }
    }

    @Test
    fun `bad input is refused`() {
        assertThrows<IllegalArgumentException> { Multigrid.centered(2) }
        assertThrows<IllegalArgumentException> { Multigrid(5, List(4) { 0.5 }) }
        assertThrows<IllegalArgumentException> { Multigrid.centered(5).tiles(area, 0f) }
    }
}
