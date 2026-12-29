package z

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.CssColors
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.*
import dev.oblac.gart.noise.poissonDiskSampling

private val size = pi("size", 1024, 256..16384) // px a side. z11-print.sweep makes it big
private val dots = pi("dots", 1)                 // where the white dots fall
private val ss = pi("ss", 3, 1..4)
private val out = ps("out", "z11")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("z11", size, size)
    println(gart)

    // every px gets its colour straight, like z1. a 0.7 circle on each px corner let the black through
    val ss = gart.fitSupersample(ss)
    val big = gart.supersampled(ss)
    draw(Gartmap(big), 2f)
    val g = big.downsample(ss)

    // the dots and the frame are px of the 1024 page
    val k = size / 1024f
    val c = g.canvas
    poissonDiskSampling(Dimension(1024, 1024).rect, 20f, random = seededRandom(dots)).forEach { (x, y) ->
        c.drawCircle(x * k, y * k, 1.5f * k, fillOf(CssColors.white).alpha(170))
    }
    c.drawBorder(gart.d, 20f * k, BwColors.clottedCream)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private var p = Palettes.colormap030
    .expandReversed()
    .expand(256)

// f(z) applied iteratively
private fun f(z: Complex): Complex {
    return (z / (exp(z) + Complex(0.355, 0.355))) * 0.01
}

private fun draw(px: Gartmap, koef: Float) {
    val d = px.d
    for (j in 0 until d.h) {
        val y = map(j + .5f, 0, d.h, -2.0, 2.0)
        for (i in 0 until d.w) {
            val x = map(i + .5f, 0, d.w, -2.0, 2.0)

            val (z, iter, convergence, maxIter) = zfunc(
                x, y, maxIterations = 100, escapeRadius = 5f, f = ::f)

            // color by iteration count with smooth shading
            px[i, j] = if (convergence == Convergence.CONVERGED) {
                val v = (z.phase() / Math.PI + 1.0) / koef
                p.safe((v * 255).toInt())
            } else {
                val v = iter.toDouble() / maxIter
                p.safe((v * 255).toInt())
            }
        }
    }
    px.drawToCanvas()
}
