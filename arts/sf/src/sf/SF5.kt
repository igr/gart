package sf

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.doubleLoop
import dev.oblac.gart.math.rndGaussian
import dev.oblac.gart.math.rndf
import dev.oblac.gart.math.seededRandom
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PathEffect
import org.jetbrains.skia.Point
import kotlin.random.Random

private val size = pi("size", 1024, 256..16384) // px a side. sf5-print.sweep makes it big
private val seed = pi("seed", 0)                // 0 is the hero, any other rolls new rays
private val rim = pi("rim", 214, 0..999)        // the jitter on the edge of the hole
private val out = ps("out", "sf5")

// a seed per eighth of the ring, from the right and up round. one seed for the ring never got
// near the old hero: 1000 rays are too many to hit at once
private val raySeeds = listOf(64399611, 37223057, 87222644, 33644563, 91651896, 63071316, 59537475, 97185476)

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("sf5", size, size)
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

    //drawGrid(c, d)

    val circle1 = Circle(d.center, 160f)
    val circle2 = Circle(d.center, 320f)

    val rnds = raySeeds.map { seededRandom(seed + it) }
    val points = circle2.points(1000)
    points.forEachIndexed { i, p -> drawRay(c, d, circle1, p, rnds[i * rnds.size / points.size]) }

    c.drawCircle(circle1, fillOf(colorBack))
    c.drawCircle(circle1, strokeOf(colorBack, 2f).apply {
        pathEffect = PathEffect.makeDiscrete(0.1f, 4f, rim)
    })

    c.drawRoundBorder(d, 10f, 40f, colorInk)
}

private fun drawGrid(c: Canvas, d: Dimension) {
    doubleLoop(Pair(100f, 100f), d.wf, d.hf, Pair(200f, 200f)) { (x, y) ->
        val point = Point(x, y)
        c.drawLine(
            Line(point.offset(-10f, -10f), point.offset(10f, 10f)),
            strokeOf(colorBold, 1f)
        )
        c.drawLine(
            Line(point.offset(10f, -10f), point.offset(-10f, 10f)),
            strokeOf(colorBold, 1f)
        )
    }
}

private fun drawRay(
    c: Canvas,
    d: Dimension,
    circle1: Circle,
    lastPoint: Point,
    rnd: Random
) {

    val rayLine = Line(circle1.center, lastPoint)
    val visibleLine = Line(rayLine.pointFromStartLen(circle1.radius), lastPoint)

    visibleLine.toPath().toPoints(100)
    val randomLen = rnd.rndGaussian(
        mean = visibleLine.length() / 2f,
        standardDeviation = visibleLine.length() / 4f
    )

    val line = Line(
        visibleLine.a,
        visibleLine.pointFromEndLen(randomLen)
    )

    c.drawLine(line, strokeOf(colorInk, 1.5f).also {
        it.pathEffect = PathEffect.makeDash(floatArrayOf(rnd.rndf(90f, 140f), rnd.rndf(8f, 28f)), 4f)
    })
}
