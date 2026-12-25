package pixelmania.tower

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.gfx.drawImage
import dev.oblac.gart.gfx.fillOfWhite
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.GaussianFunction
import dev.oblac.gart.math.rndf
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.math.toRadians
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import kotlin.math.hypot
import kotlin.math.sin

private val size = pi("size", 1024, 256..16384) // px a side. tower01-print.sweep makes it big
private val seed = pi("seed", -1336334275)      // how far each slice leans
private val out = ps("out", "tower")
private val looks = pi("looks", 2, 1..64)
private val dust = pf("dust", .35f, 0f..1f)

private const val n = 8
private val d = Dimension(1024, 1024)
private val gap = d.wf / n
private val hill = GaussianFunction(300, d.cx, 400)

private class Ramp(i: Int, lean: Float) {
    private val center = Point((i + .5f) * gap, d.cy)
    private val down = Vec2.of(lean.toRadians())
    private val height = hill(i * gap) / d.hf + sin(i * .9f + .4f) * .2f

    fun light(at: Point): Float {
        val t = .5f + center.vecTo(at).dot(down) / hypot(gap, d.hf)
        return 1 - smoothstep(.4f - height, .8f - height, t)
    }
}

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("tower", size, size)
    println(gart)

    val g = gart.gartvas()
    val c = g.canvas
    c.scale(size / d.wf, size / d.hf)
    c.drawImage(grains().image())
    c.drawCircle(d.w3, d.h3, 100f, fillOfWhite())

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun grains(): Gartmap {
    val rnd = seededRandom(seed)
    val ramps = List(n) { Ramp(it, rnd.rndf(30f, 120f)) }
    val map = Gartmap(d)
    for (y in 0 until d.h) for (x in 0 until d.w) {
        val light = ramps[x * n / d.w].light(Point(x + .5f, y + .5f))
        val hits = (1..looks).count { rnd.nextFloat() < light }
        map[x, y] = lerpColor(BwColors.richBlack, BwColors.pureWhite, hits / looks.toFloat() + dust * rnd.nextFloat())
    }
    return map
}
