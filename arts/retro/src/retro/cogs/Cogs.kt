package retro.cogs

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.drawBorder
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.pointBetween
import dev.oblac.gart.gfx.toClosedPath
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.PIf
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Point
import kotlin.math.sin

/**
 * cogs - a checkerboard where every edge between two squares gets two waves in it, the more the
 * closer it is to the sun. both squares share the edge, so they still fit, only now one has teeth
 * where the other has gaps. far off they are plain squares, near the sun cogs and stars. the cogs
 * in the sun are red. the frame cuts the outer squares in half. when it ran along an edge the
 * waves poked slivers over it.
 */
private val sunx = pf("sunx", 0.57f, -1f..2f)
private val suny = pf("suny", 0.53f, -1f..2f)
private val sunr = pf("sunr", 0.28f, 0f..2f)
private val n = pi("n", 10, 2..60)    // squares across
private val size = pi("size", 1024, 256..16384)  // px a side. cogs-print.sweep makes it big
private val out = ps("out", "cogs")

private const val SS = 3
private const val FRAME = 40f / 1024f
private const val BEND = 0.168f  // how far a wave goes off the straight edge at the sun, squares
private const val REACH = 0.75f  // where the edges are straight again, page widths from the sun
private const val CUTS = 40     // points on an edge at 1024 px, more on a bigger page
private const val MORE = 2 // squares past the frame on every side, so bent edges dont show a gap

private val paper = RetroColors.white01
private val inkFill = fillOf(RetroColors.black01)
private val redFill = fillOf(RetroColors.red01)

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("cogs", size, size)
    println(gart)

    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    draw(big.canvas, big.d)
    val g = big.downsample(ss)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun draw(c: Canvas, d: Dimension) {
    c.clear(paper)
    val frame = FRAME * d.wf
    val cell = (d.wf - 2 * frame) / n
    val origin = frame - cell / 2
    val sun = Point(sunx * d.wf, suny * d.hf)
    val m = n + 2 * MORE
    val cuts = CUTS * size / 1024

    fun corner(i: Int, j: Int) = Point(origin + (i - MORE) * cell, origin + (j - MORE) * cell)

    // the edge from a to b, made once and shared by the two squares on it
    fun edge(a: Point, b: Point): List<Point> {
        val t = (pointBetween(a, b).distanceTo(sun) / (REACH * d.wf)).coerceIn(0f, 1f)
        val s = 1f - t
        val bend = BEND * cell * s * s * (3 - 2 * s)
        val along = a.vecTo(b)
        return (0..cuts).map { k ->
            val u = k / cuts.toFloat()
            val off = bend * sin(4 * PIf * u) / cell
            Point(a.x + along.x * u - along.y * off, a.y + along.y * u + along.x * off)
        }
    }

    val across = List(m) { i -> List(m) { j -> edge(corner(i, j), corner(i + 1, j)) } }
    val down = List(m) { i -> List(m) { j -> edge(corner(i, j), corner(i, j + 1)) } }

    for (i in 0 until m - 1) for (j in 0 until m - 1) {
        if ((i + j) % 2 != 0) continue
        val outline = buildList {
            addAll(across[i][j])
            addAll(down[i + 1][j])
            addAll(across[i][j + 1].reversed())
            addAll(down[i][j].reversed())
        }
        val middle = Point(origin + (i - MORE + 0.5f) * cell, origin + (j - MORE + 0.5f) * cell)
        c.drawPath(outline.toClosedPath(), if (middle.distanceTo(sun) < sunr * d.wf) redFill else inkFill)
    }
    c.drawBorder(d, frame, paper)
}
