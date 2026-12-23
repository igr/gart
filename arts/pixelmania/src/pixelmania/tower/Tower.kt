package pixelmania.tower

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.CssColors
import dev.oblac.gart.color.gradientOf
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.GaussianFunction
import dev.oblac.gart.math.rndf
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.shader.createNoiseGrain2Filter
import org.jetbrains.skia.*
import org.jetbrains.skia.Shader.Companion.makeLinearGradient
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val size = pi("size", 1024, 256..16384) // px a side. tower01-print.sweep makes it big
private val seed = pi("seed", -1336334275)      // how far each slice leans
private val out = ps("out", "tower")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("tower", size, size)
    println(gart)

    val g = gart.gartvas()
    draw(g.canvas, Dimension(1024, 1024), size / 1024f)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

// d is the 1024 page, k makes it as big as the canvas
private fun draw(c: Canvas, d: Dimension, k: Float) {
    c.clear(CssColors.white)
    val rnd = seededRandom(seed)

    val g = GaussianFunction(300, d.cx, 400)
    val n = 8
    val gap = d.hf / n
    splitVertical(d, n)
        .forEachIndexed { i, it ->
            val height = g(i * gap) / d.hf + sin(i * 0.9f + 0.4f) * 0.2f
            val r = it.grow(2f)
            c.save()
            c.clipRect(r.scale(k))
            // scale only after the layer, else the grain comes out blurred
            c.saveLayer(createNoiseGrain2Filter(0.4f, Dimension(size, size), k))
            c.scale(k, k)
            c.drawRect(r, paint().apply {
                this.isDither = true
                this.mode = PaintMode.FILL
                this.shader = rectTow(r, rnd.rndf(30f, 120f), 0.4f - height, 0.8f - height)
            })
            c.restore()
            c.restore()
        }

    c.scale(k, k)
    c.drawCircle(d.w3, d.h3, 100f, fillOfWhite())
}

/**
 * Creates a linear gradient shader at a specified angle.
 * @param rect The rectangle to fill with the gradient
 * @param angleDegrees The angle in degrees (0° = left to right, 90° = top to bottom)
 * @return Shader with linear gradient
 */
private fun rectTow(rect: Rect, angleDegrees: Float, f1: Float, f2: Float): Shader {
    // Convert angle to radians
    val angleRad = Math.toRadians(angleDegrees.toDouble())

    val rc = rect.center()
    val centerX = rc.x
    val centerY = rc.y

    // Calculate the maximum distance from center (diagonal)
    val maxDistance = sqrt((rect.width * rect.width + rect.height * rect.height).toDouble()).toFloat() / 2

    // Calculate start and end points along the angle
    val startX = centerX - (cos(angleRad) * maxDistance).toFloat()
    val startY = centerY - (sin(angleRad) * maxDistance).toFloat()
    val endX = centerX + (cos(angleRad) * maxDistance).toFloat()
    val endY = centerY + (sin(angleRad) * maxDistance).toFloat()

    return makeLinearGradient(
        Point(startX, startY),
        Point(endX, endY),
        gradientOf(
            intArrayOf(CssColors.white, CssColors.black),
            floatArrayOf(f1, f2),
        )
    )
}

/**
 * Splits dimension d into N vertical slices (rectangles).
 * @param d The dimension to split
 * @param n The number of vertical slices
 * @return List of rectangles representing each vertical slice
 */
private fun splitVertical(d: Dimension, n: Int): List<Rect> {
    require(n > 0) { "Number of slices must be positive" }

    val sliceWidth = d.wf / n
    return (0 until n).map { i ->
        val left = i * sliceWidth
        val right = (i + 1) * sliceWidth
        Rect(left, 0f, right, d.hf)
    }
}
