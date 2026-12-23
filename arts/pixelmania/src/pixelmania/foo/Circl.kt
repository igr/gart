package pixelmania.foo

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.CssColors
import dev.oblac.gart.color.gradientOf
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.shader.createNoiseGrain2Filter
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Shader.Companion.makeSweepGradient

private val size = pi("size", 1024, 256..16384) // px a side. circl-print.sweep makes it big
private val out = ps("out", "circl")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("circl", size, size)
    println(gart)

    val g = gart.gartvas()
    draw(g.canvas, Dimension(1024, 1024), size / 1024f)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

// d is the 1024 page, k blows it up to the canvas
private fun draw(c: Canvas, d: Dimension, k: Float) {
    c.clear(CssColors.white)

    val centerPoint = d.center

    // Configuration
    val numberOfPoints = 10
    val orbitRadius = 150f
    val circleRadius = 840f

    // Calculate N points around the center
    val points = createCircleOfPoints(centerPoint, orbitRadius, numberOfPoints)

    // Draw a guide circle showing the orbit
    c.save()
    c.scale(k, k)
    c.drawCircle(centerPoint.x, centerPoint.y, orbitRadius, strokeOf(CssColors.lightGray, 1f))
    c.restore()

    // Draw circles at each calculated point
    points.forEachIndexed { index, point ->
        val color = CssColors.black
        val circle = Circle(point, circleRadius * (1f - index * 0.1f))
        c.save()
        c.clipCircle(Circle(circle.center.x * k, circle.center.y * k, circle.radius * k))
        // scale inside the layer, not before it, or the grain gets blurred
        c.saveLayer(createNoiseGrain2Filter(0.4f, Dimension(size, size), k))
        c.scale(k, k)
        c.drawCircle(circle, fillOf(color).apply {
            this.alpha = 200
            this.shader = makeSweepGradient(
                center = point.offset(100f, 100f),
                gradientOf(
                    colors = intArrayOf(color, CssColors.white, color),
                    positions = floatArrayOf(0.4f, 0.7f, 1f)
                )
            )
        })
        c.restore()
        c.restore()
    }
}
