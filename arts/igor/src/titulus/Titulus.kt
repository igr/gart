package titulus

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.fx.addGrain
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.noise.noiseOffset
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

private val seed = pi("seed", 1)
private val out = ps("out", "titulus")
private val text = ps("text", "gart")
private val note = ps("note", "")
private val sign = ps("sign", "generative art prints")
private val pitch = pf("pitch", 20f, 8f..60f)
private val wind = pf("wind", 1.1f, 0.1f..5f)
private val sunx = pf("sunx", 0.76f, -1f..2f)
private val suny = pf("suny", 0.28f, -1f..2f)
private val sunr = pf("sunr", 0.38f, 0f..2f)

private const val W = 1200  // the size the shop asks for
private const val H = 630
private const val SS = 2

private const val FRAME = 40f
private const val LETTERS = 230f
private const val WIDE = 0.6f     // a long name gets smaller letters, it never takes more of the page width
private const val SMALL = 17f
private const val CLEAR = 22f     // no lines this near the words
private const val FADE = 130f     // then this far till a line has its full length
private const val WEIGHT = 2.2f
private const val COUNTED = " small lines, not one drawn by hand"

private val paper = BwColors.oatPaper
private val ink = BwColors.dark02
private val pal = Palette(0xFFA8402C)  // the rust of the igor pieces

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("titulus", W, H)
    println(gart)

    val big = gart.supersampled(SS)
    draw(big.canvas, big.d)
    val g = big.downsample(SS)
    addGrain(g, 0.03f, seed)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun draw(c: Canvas, d: Dimension) {
    c.clear(paper)
    val k = SS.toFloat()

    // the name first, the lines have to know where to stop
    var letters = font(FontFamily.Alice, LETTERS * k)
    var box = letters.measureText(text)
    if (box.width > WIDE * d.wf) {
        letters = font(FontFamily.Alice, LETTERS * k * WIDE * d.wf / box.width)
        box = letters.measureText(text)
    }
    val small = font(FontFamily.SpaceMono, SMALL * k)
    val base = Point(d.cx - box.left - box.width / 2, d.cy - box.top - box.height / 2 - 14f * k)
    // the clearing holds the name and the small print, whichever is wider
    val wide = max(box.width, small.measureTextWidth(note.ifEmpty { "0000$COUNTED" }))
    val words = Rect.makeXYWH(d.cx - wide / 2, base.y + box.top, wide, box.height + 46f * k)

    val lines = drawLines(c, d, words)

    c.drawString(text, base.x, base.y, letters, fillOf(ink))
    val print = note.ifEmpty { "$lines$COUNTED" }
    val at = Point(d.cx - small.measureTextWidth(print) / 2, words.bottom)
    c.drawString(print, at.x, at.y, small, fillOf(pal[0]))

    // the corner, in the bottom margin under the last row
    val corner = font(FontFamily.SpaceMono, 14f * k)
    c.drawString(sign, d.wf - FRAME * k - corner.measureTextWidth(sign), d.hf - FRAME * k / 2 + 5f * k, corner, fillOf(ink))
}

// hex rows of short strokes. returns how many it drew
private fun drawLines(c: Canvas, d: Dimension, words: Rect): Int {
    val k = SS.toFloat()
    val rng = seededRandom(seed)
    val off = noiseOffset(seed.toLong()) * 100  // the wind is slow, 0.01 a seed moves nothing
    val step = pitch * k
    val frame = FRAME * k
    val sun = Point(sunx * d.wf, suny * d.hf)
    val inkLine = strokeOf(ink, WEIGHT * k).apply { strokeCap = PaintStrokeCap.ROUND }
    val rustLine = strokeOf(pal[0], WEIGHT * 1.25f * k).apply { strokeCap = PaintStrokeCap.ROUND }

    var count = 0
    var row = 0
    var y = frame + step / 2
    while (y < d.hf - frame) {
        var x = frame + step / 2 + if (row % 2 == 1) step / 2 else 0f
        while (x < d.wf - frame) {
            val at = Point(x + rng.nextFloat() * step * 0.2f, y + rng.nextFloat() * step * 0.2f)
            val far = distanceTo(words, at)
            if (far > CLEAR * k) {
                val grow = smoothstep(CLEAR * k, (CLEAR + FADE) * k, far)
                val half = step * 0.40f * grow
                val a = PIf * 1.3f * SimplexNoise.noise(at.x * wind / d.wf + off, at.y * wind / d.wf)
                val inSun = at.distanceTo(sun) < sunr * d.hf
                c.drawLine(
                    at.x - cos(a) * half, at.y - sin(a) * half,
                    at.x + cos(a) * half, at.y + sin(a) * half,
                    if (inSun) rustLine else inkLine,
                )
                count++
            }
            x += step
        }
        y += step * 0.866f
        row++
    }
    return count
}

private fun distanceTo(r: Rect, p: Point): Float =
    hypot(max(max(r.left - p.x, p.x - r.right), 0f), max(max(r.top - p.y, p.y - r.bottom), 0f))
