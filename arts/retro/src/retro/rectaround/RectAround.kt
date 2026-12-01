package retro.rectaround

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.angle.Angle
import dev.oblac.gart.angle.Degrees
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.Transform
import dev.oblac.gart.math.doubleLoop
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Path
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect

private val size = pi("size", 1280, 256..16384)  // px a side. rectaround-print.sweep makes it big
private val out = ps("out", "rectaround")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("rectaround", size, size)
    println(gart)

    // its all px of the 1280 page, so it draws there and the canvas scales it up to size
    val g = gart.gartvas()
    g.canvas.scale(size / 1280f, size / 1280f)
    draw(g.canvas, Dimension(1280, 1280))

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun draw(c: Canvas, d: Dimension) {
    c.clear(RetroColors.black01)

    val gap = 128f
    val n = 10  // number of squares
    val w = (d.w - 2 * gap) / n
    val deltaAngle = 66f / n
    doubleLoop(n, n) { (i, j) ->
        val x = i * w + gap
        val y = j * w + gap
        val r = Rect.makeXYWH(x, y, w, w).shrink(5f)

        val path = r.rotate(r.center(), Degrees.of(i * deltaAngle))
        c.drawPath(path, fillOf(RetroColors.white01))
        //c.drawRotatedRect(r.center(), w - 10f, w - 10f, Degrees.of(i * deltaAngle), strokeOfBlue(2f))
        c.drawRotatedRect(r.center(), w /3, w /3, Degrees.of((n-i -1) * deltaAngle), fillOf(RetroColors.red01))
    }
}

private fun Rect.rotate(center: Point, angle: Angle): Path {
    val transformation = Transform.rotate(center, angle)
    return points().map { transformation(it) }.toClosedPath()
}
