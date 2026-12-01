package retro.quilt

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.drawBorder
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.toClosedPath
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Point
import kotlin.math.floor

/**
 * quilt - squares cut on the diagonal, half ink and half paper, the half-square triangles of a
 * patchwork. the ink half sits in the corner nearest the sun. in rings it flips to the far corner
 * every other ring out, and the triangles line up into zigzag rings round the sun. in star it
 * never flips and every one points at the sun. the patches in the sun are red.
 */
private val sunx = pf("sunx", 0.62f, -1f..2f)
private val suny = pf("suny", 0.58f, -1f..2f)
private val sunr = pf("sunr", 0.28f, 0f..2f)
private val n = pi("n", 12, 2..80)        // squares across
private val rule = ps("rule", "rings")    // rings | star
private val size = pi("size", 1024, 256..16384)  // px a side. quilt-print and quilt-star-print make it big
private val out = ps("out", if (rule == "star") "quilt-star" else "quilt")

private const val SS = 3
private const val FRAME = 40f / 1024f

private val paper = RetroColors.white01
private val inkFill = fillOf(RetroColors.black01)
private val redFill = fillOf(RetroColors.red01)

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("quilt", size, size)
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
    val sun = Point(sunx * d.wf, suny * d.hf)

    for (i in -1..n) for (j in -1..n) {
        val square = listOf(Point(0f, 0f), Point(cell, 0f), Point(cell, cell), Point(0f, cell)).map { it.offset(frame + i * cell, frame + j * cell) }
        val off = sun.vecTo(Point(frame + (i + 0.5f) * cell, frame + (j + 0.5f) * cell))
        val near = when {
            off.x <= 0 && off.y <= 0 -> 2
            off.x > 0 && off.y <= 0 -> 3
            off.x > 0 -> 0
            else -> 1
        }
        val ring = floor(off.length() / cell).toInt()
        val corner = if (rule == "rings" && ring % 2 == 1) (near + 2) % 4 else near
        // the triangle with its square corner there
        val half = listOf(square[(corner + 3) % 4], square[corner], square[(corner + 1) % 4])
        c.drawPath(half.toClosedPath(), if (off.length() < sunr * d.wf) redFill else inkFill)
    }
    c.drawBorder(d, frame, paper)
}
