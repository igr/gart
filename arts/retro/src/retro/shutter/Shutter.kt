package retro.shutter

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.gfx.drawBorder
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.pixels.boxDownsample
import org.jetbrains.skia.Point
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * shutter - a wheel of leaf blades round the sun, printed one row at a time from the top while it
 * turns. every row catches the wheel a bit further round, so a blade that turns with the print
 * stretches into a long hook, and one that turns against it gets cut short.
 */
private val sunx = pf("sunx", 0.55f, -1f..2f)
private val suny = pf("suny", 0.5f, -1f..2f)
private val sunr = pf("sunr", 0.12f, 0f..1f)
private val blades = pi("blades", 5, 1..24)
private val turns = pf("turns", 0.8f, -4f..4f) // how far the wheel turns while the page prints. 0 is a still wheel
private val size = pi("size", 1024, 256..16384)  // px a side. shutter-print.sweep makes it big
private val out = ps("out", "shutter")

private const val SS = 3
private const val FRAME = 40f / 1024f
private const val REACH = 0.62f // blade tips, page widths from the hub. past the right edge on purpose
private const val FAT = 0.55f   // a blade at its widest, of the gap from one blade to the next

private val paper = RetroColors.white01
private val ink = RetroColors.black01
private val red = RetroColors.red01

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("shutter", size, size)
    println(gart)

    val ss = gart.fitSupersample(SS)
    val px = print(gart.d.w * ss, gart.d.h * ss)
    val g = gart.gartvas()
    Gartmap(g).use { m ->
        boxDownsample(px, ss, m)
        m.drawToCanvas()
    }
    g.canvas.drawBorder(gart.d, FRAME * gart.d.wf, paper)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

// the wheel row by row. a blade is a leaf from the hub to its tip, sin wide, like a blur
private fun print(w: Int, h: Int): IntArray {
    val px = IntArray(w * h)
    val hub = Point(sunx * w, suny * h)
    val core = sunr * w
    val tip = REACH * w
    for (y in 0 until h) {
        val turned = turns * TAUf * (y - hub.y) / h
        for (x in 0 until w) {
            val dx = x - hub.x
            val dy = y - hub.y
            val rho = sqrt(dx * dx + dy * dy)
            px[y * w + x] = when {
                rho < core -> red
                rho >= tip -> paper
                else -> {
                    val k = ((atan2(dy, dx) - turned) / TAUf * blades).mod(1f) // where in one blade and its gap
                    val t = (rho - core) / (tip - core)
                    if (abs(k - 0.5f) < FAT * 0.5f * sin(PIf * t)) ink else paper
                }
            }
        }
    }
    return px
}
