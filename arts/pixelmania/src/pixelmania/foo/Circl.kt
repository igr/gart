package pixelmania.foo

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.gfx.Circle
import dev.oblac.gart.gfx.createCircleOfPoints
import dev.oblac.gart.gfx.drawImage
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.lerp
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.math.smoothstep
import org.jetbrains.skia.Point
import kotlin.math.atan2
import kotlin.random.Random

private val size = pi("size", 1024, 256..16384) // px a side. circl-print.sweep makes it big
private val seed = pi("seed", 1)
private val out = ps("out", "circl")
private val looks = pi("looks", 2, 1..64)
private val dust = pf("dust", .35f, 0f..1f)

private val d = Dimension(1024, 1024)
private val discs = createCircleOfPoints(d.center, 150f, 10).mapIndexed { i, p -> Disc(Circle(p, 84f * (10 - i))) }

private class Disc(private val circle: Circle) {
    private val hub = circle.center.offset(100f, 100f)

    fun over(light: Float, at: Point, rnd: Random): Float {
        if (!circle.contains(at)) return light
        val turn = (atan2(at.y - hub.y, at.x - hub.x) / TAUf).mod(1f)
        val sweep = smoothstep(.4f, .7f, turn) * smoothstep(1f, .7f, turn)
        val hits = (1..looks).count { rnd.nextFloat() < sweep }
        return lerp(light, hits / looks.toFloat(), .78f)
    }
}

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("circl", size, size)
    println(gart)

    val g = gart.gartvas()
    val c = g.canvas
    c.scale(size / d.wf, size / d.hf)
    c.drawImage(grains().image())

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun grains(): Gartmap {
    val rnd = seededRandom(seed)
    val map = Gartmap(d)
    for (y in 0 until d.h) for (x in 0 until d.w) {
        val at = Point(x + .5f, y + .5f)
        val light = discs.fold(1f) { light, disc -> disc.over(light, at, rnd) }
        map[x, y] = lerpColor(BwColors.richBlack, BwColors.pureWhite, light + dust * rnd.nextFloat())
    }
    return map
}
