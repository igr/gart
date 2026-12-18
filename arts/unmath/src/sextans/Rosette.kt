package sextans

import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.ToneCurve
import dev.oblac.gart.color.linearOf
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.drawCircle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.math.TAU
import dev.oblac.gart.vector.Vec3
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Point
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

private val inks = Palette(0xffa5f0fb, 0xff67dfc7, 0xff16c5c1, 0xff0088b0, 0xff154e99,
    0xff1d3364, 0xffd73924, 0xfffc8336, 0xffffd177, 0xffffeac4)
internal val side = pi("size", 1600, 400..4000)
private val twist = pf("twist", -.39f) // radians per ring
private val spread = pf("spread", .12f, 0f..1f)
private val bend = pf("bend", .68f, 0f..1.2f)
private val exposure = pf("exposure", .36f, .01f..4f)
private val step = .036f * side
private val half = .5f * side

// keep adding the digits until there's just one. 3, 6 and 9 would mean a multiple of 3.
private val roots = listOf(1, 2, 4, 5, 7, 8)

internal class Star(p: Prime) {
    private val sector = roots.indexOf(p.n % 9)
    val angle = (TAU * (sector + spread * (p.n - 550000) / 900000) / 6 + p.steps * twist).toFloat()
    val r = step * p.steps
    private val cos = cos(angle)
    private val sin = sin(angle)
    val at = handle(0f, 0f)
    fun handle(dr: Float, reach: Float) = Point(half + (r + dr) * cos - reach * sin, half + (r + dr) * sin + reach * cos)
}

private class Arc(a: Star, b: Star) {
    private val p = a.at
    private val q = b.at
    private val delta = b.angle - a.angle
    private val reach = (b.r + a.r) * (2f / 3) * tan(atan2(sin(delta), cos(delta)) / 4) * bend
    // pull both handles back a little. close neighbours need almost no curl.
    private val curl = .36f * abs(sin(delta * .5f))
    private val c = a.handle(a.r * curl, reach - 2 * a.r * curl)
    private val d = b.handle(b.r * curl, -reach - 2 * b.r * curl)

    // a stroke on the busy rings is fainter than 1/255. i put the light into
    // floats and wait until the whole sheet is done to turn it into colour.
    fun trace(light: FloatArray, weight: Float) {
        val n = (1.5f * (p.distanceTo(c) + c.distanceTo(d) + d.distanceTo(q))).toInt().coerceAtLeast(1)
        for (i in 0 until n) {
            val t = (i + .5f) / n
            val u = 1f - t
            val w = u * u * u
            val h = 3f * u * u * t
            val j = 3f * u * t * t
            val l = t * t * t
            val x = p.x * w + c.x * h + d.x * j + q.x * l
            val y = p.y * w + c.y * h + d.y * j + q.y * l
            if (x < 0 || y < 0 || x >= side - 1 || y >= side - 1) continue
            val k = x.toInt() + side * y.toInt()
            val fx = x - x.toInt()
            val fy = y - y.toInt()
            light[k] += weight * (1 - fx) * (1 - fy)
            light[k + 1] += weight * fx * (1 - fy)
            light[k + side] += weight * (1 - fx) * fy
            light[k + side + 1] += weight * fx * fy
        }
    }

    fun path() = PathBuilder().moveTo(p).cubicTo(c, d, q).detach()
}

internal fun rosette(map: Gartmap, graph: Primes, stars: Map<Prime, Star>) {
    val light = FloatArray(side * side)
    val red = FloatArray(light.size)
    val green = FloatArray(light.size)
    val blue = FloatArray(light.size)
    for (ring in graph.rings.drop(1)) {
        val k = ring.first().steps
        val color = linearOf(inks[k - 1])
        val weight = (k * side / (1200f * ring.size)).pow(.72f)
        light.fill(0f)
        for (p in ring) {
            val head = stars.getValue(p)
            for (q in p.previous) Arc(stars.getValue(q), head).trace(light, weight)
        }
        for (i in light.indices) {
            red[i] += light[i] * color.x
            green[i] += light[i] * color.y
            blue[i] += light[i] * color.z
        }
    }
    val tone = ToneCurve(exposure, 1f / 2.2f)
    val dark = linearOf(BwColors.abyss) * (1 / exposure)
    for (i in light.indices) map.pixels[i] = tone.rgb(dark + Vec3(red[i], green[i], blue[i]))
}

internal fun highlight(c: Canvas, path: List<Prime>, stars: Map<Prime, Star>) {
    val size = side / 1400f
    val points = path.map(stars::getValue)
    val shadow = strokeOf(BwColors.abyss, 8f * size)
    val thread = strokeOf(BwColors.paperWhite, 3.5f * size)
    points.zipWithNext { a, b ->
        Arc(a, b).path().use {
            c.drawPath(it, shadow)
            c.drawPath(it, thread)
        }
    }
    val black = fillOf(BwColors.abyss)
    val white = fillOf(BwColors.paperWhite)
    for (star in points) {
        val r = if (star == points.last()) 12f else 7f
        c.drawCircle(star.at, (r + 4) * size, black)
        c.drawCircle(star.at, r * size, white)
    }
}
