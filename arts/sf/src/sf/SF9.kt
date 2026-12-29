package sf

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.noise.Perlin
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Point
import kotlin.math.cos
import kotlin.math.sin

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("sf9", size, size)
    println(gart)

    val g = gart.gartvas()
    val c = g.canvas
    // all of it is in px of a 1024 page, the canvas zooms it to the print
    c.scale(size / 1024f, size / 1024f)
    draw(c, Dimension(1024, 1024))

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private val size = pi("size", 1024, 256..16384)  // px a side. sf9-print.sweep makes it big
private val out = ps("out", "sf9")
private val k = size / 1024f

private val colorBack = RetroColors.black01
private val colorInk = RetroColors.white01
private val colorBold = RetroColors.red01

private fun draw(c: Canvas, d: Dimension) {
    c.clear(colorBack)

    val center = d.center.offset(100f, 100f)

    repeat(600) {
        drawWiggyCircle(c, center.offset(
            dx = sin(it * 0.1f + 1f) * 100f,
            dy = cos(it * 0.04f) * 100f,
        ), it * 8f, colorInk)
    }

    val moonCenter = center.offset(50f, 100f)
    val moonRadius = 80f
    val moon = Circle(moonCenter, moonRadius)

    c.drawCircle(moon, fillOf(colorBold))

    c.drawRoundBorder(d, 10f, 40f, colorInk)
}

private fun drawWiggyCircle(c: Canvas, center: Point, radius: Float, color: Int) {
    val pscale = 0.01

    Circle(center.x, center.y, radius)
        .points((300 * k).toInt())    // 300 on the 1024 page. a print needs more or the corners show
        .map {
            val noise = Perlin.noise(it.x * pscale, it.y * pscale, 0.0)
            it.moveTowards(center, -noise.toFloat() * 20f)
        }
        .toClosedPath()
        .let {
            c.drawPath(it, strokeOf(color, 1f).also {
                it.alpha = 190
            })
        }

}
