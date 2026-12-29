package z

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.drawBorder
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.Complex
import dev.oblac.gart.math.Complex.Companion.real
import dev.oblac.gart.math.floor
import dev.oblac.gart.math.map
import dev.oblac.gart.math.sqrt
import kotlin.math.E

private val size = pi("size", 1024, 256..16384) // px a side. z2-print.sweep makes it big
private val ss = pi("ss", 3, 1..4)
private val out = ps("out", "z2")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("z2", size, size)
    println(gart)

    // every px gets its colour straight, like z1. drawPoint on the px corners let a third of the black through
    val ss = gart.fitSupersample(ss)
    val big = gart.supersampled(ss)
    draw(Gartmap(big))
    val g = big.downsample(ss)
    g.canvas.drawBorder(gart.d, 20f * size / 1024f, BwColors.coconutMilk)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

//private val p = Palettes.colormap058.expand(256)
private val p = Palettes.colormap100.expand(256)

private fun draw(px: Gartmap) {
    val d = px.d
    for (j in 0 until d.h) {
        val y = map(j + .5f, 0, d.h, -4, 4)
        for (i in 0 until d.w) {
            val x = map(i + .5f, 0, d.w, -4, 4)

            // formula
            val z = Complex(x, y)
            val z2 = sqrt(real(1) + real(E).pow(-z))

            // draw
            val z3 = floor(z2 * 2)
            val r = z3.norm() + (x-2*y) + (z3.phase() / 4)
            val v = r / 18

            // a quarter turn left, the canvas was rotated -90 for it before
            px[j, d.h - 1 - i] = p.safe((v * 255).toInt())
        }
    }
    px.drawToCanvas()
}
