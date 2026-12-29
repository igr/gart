package palecircles.shad

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.gfx.alpha
import dev.oblac.gart.gfx.center
import dev.oblac.gart.gfx.drawCircle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.doubleLoop
import dev.oblac.gart.math.rndi
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.shader.createNoiseGrainFilter
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Rect
import kotlin.random.Random

private val size = pi("size", 1280, 256..16384)  // px a side. shad-print.sweep makes it big
private val seed = pi("seed", 0) // 0 is the hero, any other rolls new halves
private val out = ps("out", "shad")

// a seed per column, left to right, each rolls how see-through its 32 halves are. one seed for
// the page never got near the old hero: 256 halves are too many to hit at once
private val columnSeeds = listOf(494914852, 323446428, 894138109, 424379906, 745149025, 874471013, 968143325, 659071051)

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("shad", size, size)
    println(gart)

    // no scaled canvas here: skia runs the grain filter before the scale and the rims go soft
    val g = gart.gartvas()
    draw(g.canvas, gart.d)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun draw(c: Canvas, d: Dimension) {
    val rnds = columnSeeds.map { seededRandom(seed + it) }
    c.clear(RetroColors.black01)

    val gap = d.w / 8
    val n = 8
    val w = (d.width - 2 * gap) / n
    val fill1 = fillOf(RetroColors.white01).apply {
        this.imageFilter = createNoiseGrainFilter(0.2f, d, cell = d.wf / 1280f)
    }
    val fill2 = fillOf(RetroColors.red01)
    doubleLoop(n, n) { (i, j) ->
        val x = gap + i * w
        val y = gap + j * w
        val r = Rect.makeXYWH(x, y, w, w)
        val fill = if (i == 5) fill2 else fill1
        repeat(2) {
            val delta = (w/2) * it
            val yy = y + delta
            c.save()
            c.clipRect(Rect.makeXYWH(x, yy, w / 2, w))
            c.drawCircle(r.center().offset(0f, delta), w / 2, fill.alpha(rndAlpha(rnds[i])))
            c.restore()
            c.save()
            c.clipRect(Rect.makeXYWH(x + w / 2, yy, w / 2, w))
            c.drawCircle(r.center().offset(0f, delta), w / 2, fill.alpha(rndAlpha(rnds[i])))
            c.restore()
        }
    }
}

private fun rndAlpha(rnd: Random) = rnd.rndi(5, 15) * 10
