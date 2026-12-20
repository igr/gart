package dev.oblac.gart

import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.Circle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.gfx.toClosedPath
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.math.Complex
import dev.oblac.gart.mobius.mobiusLace
import dev.oblac.gart.mobius.mobiusLine
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Rect
import kotlin.math.ln

/**
 * ExampleMobius: what two Möbius maps pile up when you apply them again and again.
 * Left, the maps touch - lace made of circles, one picture for each fraction.
 * Right, they are loose - only one curled line is left, from two complex numbers.
 *
 * Controls (focus the window):
 *   LEFT / RIGHT  another fraction        UP / DOWN  another pair of numbers
 */
private val fractions = listOf(1 to 15, 0 to 1, 1 to 2, 1 to 3, 3 to 10, 5 to 13, 1 to 40, 21 to 55)

private val pairs = listOf(
    Pair(Complex(1.91, 0.05), Complex(1.91, 0.05)),
    Pair(Complex(1.87, 0.1), Complex(1.87, -0.1)),
    Pair(Complex(2.2, 0.0), Complex(2.2, 0.0)),
    Pair(Complex(1.2, 0.3), Complex(1.3, 0.1)), // never settles
)

// small to big
private val pal = Palette(0xFF7C2333, 0xFFCA4D23, 0xFFCAA023, 0xFFEAD9A8)

private fun Canvas.lace(p: Int, q: Int) {
    val rim = Circle(400f, 400f, 360f)
    drawCircle(rim.x, rim.y, rim.radius, fillOf(BwColors.inkBlack))
    for (c in mobiusLace(p, q, rim, smallest = 0.5f)) {
        drawCircle(c.x, c.y, c.radius, fillOf(pal.sample(ln(c.radius / 0.5f) / ln(rim.radius))))
    }
    drawString("$p/$q", 24f, 776f, font(FontFamily.IBMPlexMono, 20f), fillOf(BwColors.inkBlack))
}

private fun Canvas.line(ta: Complex, tb: Complex) {
    val line = mobiusLine(ta, tb, Rect.makeXYWH(840f, 40f, 720f, 720f), detail = 0.5f)
    if (line != null) drawPath(line.toClosedPath(), strokeOf(BwColors.inkBlack, 1f))
    val text = "$ta and $tb" + if (line == null) " never settle" else ""
    drawString(text, 824f, 776f, font(FontFamily.IBMPlexMono, 20f), fillOf(BwColors.inkBlack))
}

fun main(args: Array<String>) {
    val gart = Gart.of("mobius", 1600, 800)
    val g = gart.gartvas()
    var fraction = 0
    var pair = 0

    fun draw() {
        val (p, q) = fractions[fraction]
        val (ta, tb) = pairs[pair]
        g.canvas.clear(BwColors.warmPaper)
        g.canvas.lace(p, q)
        g.canvas.line(ta, tb)
    }

    draw()
    gart.saveImage(g)
    if (detectHeadlessFlags(args)) return

    var image = g.snapshot()
    gart.window().showImage { image }.onKey {
        when (it) {
            Key.KEY_RIGHT -> fraction = (fraction + 1) % fractions.size
            Key.KEY_LEFT -> fraction = (fraction + fractions.size - 1) % fractions.size
            Key.KEY_DOWN -> pair = (pair + 1) % pairs.size
            Key.KEY_UP -> pair = (pair + pairs.size - 1) % pairs.size
            else -> return@onKey
        }
        draw()
        image = g.snapshot()
    }
}
