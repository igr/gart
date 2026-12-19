package dev.oblac.gart.tiling

import dev.oblac.gart.gfx.Poly4
import dev.oblac.gart.gfx.center
import dev.oblac.gart.gfx.points
import dev.oblac.gart.math.Complex
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.random.Random

/**
 * One tile of a [Multigrid]. All four sides have the same length.
 *
 * - [shape] is the tile on the page.
 * - [rank] tells which shape it is: 0 is the thinnest, [Multigrid.shapes] - 1 the fattest. The
 *   narrow angle is `(rank + 1) * 180 / sets` degrees.
 * - [along] is the unit vector along the long diagonal. Shade by it and the tiles look like cubes.
 *   A square has no long diagonal, so there it is one of the two, always the same one.
 */
class Rhomb internal constructor(val shape: Poly4, val rank: Int, val along: Vec2)

/**
 * A tiling with no gaps, made from [sets] sets of parallel lines (de Bruijn's multigrid method).
 * From 4 sets up it never repeats.
 *
 * The lines of a set are one step apart, and each set is turned by the same angle from the one
 * before. Each point where two lines cross gives one tile, and the sides of the tile are square
 * to the two lines. To place it, count the lines between the middle and the crossing, set by set,
 * and walk one side for each line.
 *
 * 4 sets give squares and thin rhombs in eight pointed stars (Ammann-Beenker). 5 sets give the two
 * rhombs of Penrose, if the pushes add up to a whole number. More sets give more [shapes].
 *
 * [push] moves each set off the middle, in steps. One whole step brings the same tiling back, so
 * a push that grows by 1 is a loop; on the way the tiles flip a few at a time. No three lines may
 * cross in one point, because the tiles overlap there. [centered] and [random] never do that. All
 * pushes 0 does.
 */
class Multigrid(val sets: Int, val push: List<Double>) {

    init {
        require(sets >= 3) { "a tiling needs at least 3 sets of lines, got $sets" }
        require(push.size == sets) { "each of the $sets sets needs its push, got ${push.size}" }
    }

    /** How many shapes of tiles there are. */
    val shapes: Int = sets / 2

    // the first one points up, so a centered tiling is the same on the left and on the right
    private val dirs = List(sets) { Complex.fromPolar(1.0, it * (if (sets % 2 == 0) PI else 2 * PI) / sets - PI / 2) }

    /**
     * All tiles that touch [area]. A side is [edge] px long. The lines are pushed off [middle], so a
     * [centered] tiling turns round that point. It can be anywhere, also off the area.
     */
    fun tiles(area: Rect, edge: Float, middle: Point = area.center()): List<Rhomb> {
        require(edge > 0f) { "edge must be positive, got $edge" }
        // the count rounds up, so it is half a line too much on average. without the 0.5 the middle of
        // a centered tiling is off when the sets are even
        val home = dirs.indices.fold(Complex.ZERO) { sum, i -> sum - dirs[i] * (push[i] + 0.5) }

        // a corner is at sets / 2 times its crossing, and never more than sets / 2 sides off that
        val reach = area.points().maxOf { hypot((it.x - middle.x).toDouble(), (it.y - middle.y).toDouble()) } / edge
        val far = 2 * reach / sets + 1
        val lines = ceil(far).toInt() + ceil(push.maxOf { abs(it) }).toInt()

        val res = mutableListOf<Rhomb>()
        for (i in 0 until sets) for (j in i + 1 until sets) {
            val a = dirs[i]
            val b = dirs[j]
            val cross = a.real * b.imag - a.imag * b.real
            val dot = a.real * b.real + a.imag * b.imag
            // a square is 0 but for rounding, and rounding must not choose its diagonal
            val long = if (dot < -1e-9) a - b else a + b
            val along = Vec2(long.real, long.imag).normalize()
            val rank = rank(j - i)
            for (p in -lines..lines) for (q in -lines..lines) {
                // doubles, because other lines pass very close to a crossing: 3e-6 of a step with 27 sets
                val u = p - push[i]
                val v = q - push[j]
                val x = (u * b.imag - v * a.imag) / cross
                val y = (v * a.real - u * b.real) / cross
                if (hypot(x, y) > far) continue
                var cx = home.real
                var cy = home.imag
                for (k in dirs.indices) {
                    val dir = dirs[k]
                    val steps = when (k) {
                        i -> p.toDouble()
                        j -> q.toDouble()
                        else -> ceil(x * dir.real + y * dir.imag + push[k])
                    }
                    cx += steps * dir.real
                    cy += steps * dir.imag
                }
                fun corner(s: Int, t: Int) = Point(
                    (middle.x + edge * (cx + s * a.real + t * b.real)).toFloat(),
                    (middle.y + edge * (cy + s * a.imag + t * b.imag)).toFloat()
                )
                val corners = listOf(corner(0, 0), corner(1, 0), corner(1, 1), corner(0, 1))
                if (corners.touch(area)) res += Rhomb(Poly4(corners[0], corners[1], corners[2], corners[3]), rank, along)
            }
        }
        return res
    }

    // from the thinnest shape up. sets that are [apart] sets from each other always make the same one
    private fun rank(apart: Int): Int {
        val angle = if (sets % 2 == 0) apart else 2 * apart % sets
        return minOf(angle, sets - angle) - 1
    }

    companion object {
        /** The tiling that looks the same all the way round its middle. 5 sets are Penrose. */
        fun centered(sets: Int) = Multigrid(sets, List(sets) { if (sets == 5) 0.4 else 0.5 })

        /** A part of the tiling from anywhere, so it has no such middle. 5 sets are Penrose here too. */
        fun random(sets: Int, rnd: Random): Multigrid {
            val push = List(sets) { rnd.nextDouble() }
            return Multigrid(sets, if (sets == 5) push.take(4) + -push.take(4).sum() else push)
        }
    }
}

private fun List<Point>.touch(area: Rect) =
    maxOf { it.x } >= area.left && minOf { it.x } <= area.right && maxOf { it.y } >= area.top && minOf { it.y } <= area.bottom
