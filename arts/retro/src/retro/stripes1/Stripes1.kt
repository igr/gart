package retro.stripes1

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PaintStrokeCap
import kotlin.math.sin

private val phase = pf("phase", 0.38874f, -0.4f..0.4f) // where the bottom wave starts. it was a new random pick every run, this is the one in stripes1.png
private val size = pi("size", 1024, 256..16384)  // px a side. stripes1-print.sweep makes it big
private val out = ps("out", "stripes1")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("stripes1", size, size)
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
    val gap = 40

    drawFromBottom(c, d, gap)
    drawFromTop(c, d, gap)

    c.drawBorder(d, 30f, colorBack)

    // delete
    c.drawLine(d.wf - 32f, 0f, d.w - 32f, d.hf, strokeOf(colorBack, 5f))
}

private val stroke = 20f

private fun drawFromBottom(c: Canvas, d: Dimension, gap: Int) {
    val h = 800f

    val yyOff = phase
    val yyPeriod = 0.005f//rndf(0.0005f, 0.002f)

    (0 until d.w step gap).forEachIndexed { _, x ->
        val xx = x.toFloat()
        val yy = sin(yyOff + xx * yyPeriod) * h / 2 + 300f

        val line = Line.of(xx, yy, xx, d.hf)
        c.drawLine(line, strokeOf(colorInk, stroke).apply {
            this.strokeCap = PaintStrokeCap.ROUND
        })
    }
}

private fun drawFromTop(c: Canvas, d: Dimension, gap: Int) {
    val h = 600f
    val y = d.hf

    val yyPeriod = 0.004f
    (0 until d.w step gap).forEachIndexed { i, x ->
        val xx = (x + gap / 2).toFloat()
        val yy = y - d.cy + sin(xx * yyPeriod) * h / 2

        val line = Line.of(xx, yy, xx, 0f)

        c.drawLine(line, strokeOf(colorInk, stroke).apply {
            this.strokeCap = PaintStrokeCap.ROUND
        })

        if (i == 7) {
            c.drawCircle(300f, 280f, 180f, fillOf(colorBold))
        }
    }
}
