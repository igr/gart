package retro.allcircles

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import org.jetbrains.skia.Canvas

private val size = pi("size", 1024, 256..16384)  // px a side. all-circles-print.sweep makes it big
private val out = ps("out", "all-circles")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("all-circles", size, size)
    println(gart)

    // its all px of the 1024 page, so it draws there and the canvas scales it up to size
    val g = gart.gartvas()
    g.canvas.scale(size / 1024f, size / 1024f)
    draw(g.canvas, Dimension(1024, 1024))

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun draw(c: Canvas, d: Dimension) {
    c.clear(RetroColors.white01)

    gridOfDimension(d, 10, 10).forEach {
        val r = it.rect
        val cx = r.center().x
        val cy = r.center().y

        val i = it.row
        val j = it.col
        val radius = (4 * i + 4 * j + 14f) * 0.9f

        c.save()
        c.clipRect(r)
        val circle = Circle(cx, cy, radius)
        c.drawCircle(circle, fillOf(RetroColors.black01))

        c.save()
        c.clipCircle(circle)
        c.drawCircle(620f, 620f, 284f, fillOf(RetroColors.red01))
        c.restore()

        c.restore()
    }

    c.drawBorder(d, 40f, RetroColors.white01)
}
