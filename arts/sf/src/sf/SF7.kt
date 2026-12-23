package sf

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.gfx.Circle
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.rndGaussian
import dev.oblac.gart.math.seededRandom
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.PaintStrokeCap
import kotlin.random.Random

private val size = pi("size", 1024, 256..16384) // px a side. sf7-print.sweep makes it big
private val white = pi("white", 183193606)      // how far each white line goes. a seed per colour, so i can roll one and keep the other
private val red = pi("red", 24417419)
private val out = ps("out", "sf7")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("sf7", size, size)
    println(gart)

    // its all px of the 1024 page, so it draws there and the canvas scales it up to size
    val g = gart.gartvas()
    g.canvas.scale(size / 1024f, size / 1024f)
    draw(g.canvas, Dimension(1024, 1024))

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private val colorBack = RetroColors.black01
private val colorInk = RetroColors.white01
private val colorBold = RetroColors.red01

private fun draw(c: Canvas, d: Dimension) {
    c.clear(colorBack)

    val sun = Circle(d.center, 400f)
    c.save()
    c.rotate(-10f, d.cx, d.cy)
    drawSun(sun, c, seededRandom(white), colorInk, 80f) { x, y -> (x + y) / 2 + 140 }
    drawSun(sun, c, seededRandom(red), colorBold, 80f) { x, y -> (x + y) / 2 - 40 }
    c.restore()

}

private fun drawSun(sun: Circle, c: Canvas, rnd: Random, colorInk: Int, stdev: Float, mean: (Float, Float) -> Float) {
    c.save()
    c.clipPath(sun.toPath(), ClipMode.INTERSECT, true)
    val fromY = (sun.center.y - sun.radius).toInt()
    val toY = (sun.center.y + sun.radius).toInt()

    val fromX = sun.center.x - sun.radius
    val toX = sun.center.x + sun.radius / 3
    val meanX = mean(fromX, toX)

    // draw random lines from left edge
    for (i in fromY until toY step 18) {
//        val x = rndf(fromX, toX)
        val x = rnd.rndGaussian(meanX, stdev)
        if (i == fromY) continue // the top line only touches the circle, it leaves a speck. roll it anyway, the rest hang on it
        val y = i.toFloat()
        val stroke = 10f
        c.drawLine(0f, y, x, y, strokeOf(colorInk, stroke).apply {
            this.strokeCap = PaintStrokeCap.ROUND
        })
    }
    c.restore()
}
