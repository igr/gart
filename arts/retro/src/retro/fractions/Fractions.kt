package retro.fractions

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.drawBorder
import dev.oblac.gart.gfx.drawCircle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Point
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

/**
 * fractions - every fraction p/q gets a disc 1/q^2 across, standing on a line at p/q. two
 * fractions with nothing simpler between them, like 1/2 and 2/3, give discs that just touch,
 * and no two ever overlap. 0/1 and 1/1 are the big half discs on the side edges, they meet in
 * the middle, and the rest is lace going down to dust on the lines. a line at the top grows the
 * same lace downward. the sun shows through the ink.
 */
private val sunx = pf("sunx", 0.62f, -1f..2f)
private val suny = pf("suny", 0.58f, -1f..2f)
private val sunr = pf("sunr", 0.28f, 0f..2f)
private val strips = pi("strips", 1, 1..12) // units across and strips down. 2 is a grid of buttons with lace between
private val size = pi("size", 1024, 256..16384)  // px a side. fractions-print.sweep makes it big
private val out = ps("out", "fractions")

private const val SS = 3
private const val FRAME = 40f / 1024f
private const val GAP = 1.2f

private val paper = RetroColors.white01
private val inkFill = fillOf(RetroColors.black01)
private val redFill = fillOf(RetroColors.red01)

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("fractions", size, size)
    println(gart)

    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    draw(big.canvas, big.d)
    val g = big.downsample(ss)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private class Disc(val at: Point, val r: Float)

private fun draw(c: Canvas, d: Dimension) {
    c.clear(paper)
    val discs = discs(d)
    discs.forEach { c.drawCircle(it.at, it.r, inkFill) }

    c.save()
    c.clipPath(PathBuilder().addCircle(sunx * d.wf, suny * d.hf, sunr * d.wf).detach(), true)
    discs.forEach { c.drawCircle(it.at, it.r, redFill) }
    c.restore()

    c.drawBorder(d, FRAME * d.wf, paper)
}

private fun discs(d: Dimension): List<Disc> {
    val frame = FRAME * d.wf
    val unit = (d.wf - 2 * frame) / strips
    val gap = GAP * d.wf / 1024f
    val res = mutableListOf<Disc>()
    for (k in 0 until strips) {
        val top = frame + k * unit
        val bottom = top + unit
        var q = 1
        while (unit / (2f * q * q) > gap) {
            val r = unit / (2f * q * q)
            for (p in floor(-frame / unit * q).toInt()..ceil((d.wf - frame) / unit * q).toInt()) {
                if (gcd(abs(p), q) != 1) continue
                val x = frame + p.toFloat() / q * unit
                res += Disc(Point(x, bottom - r), r - gap)
                if (q > 1) res += Disc(Point(x, top + r), r - gap)
            }
            q++
        }
    }
    return res
}

private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
