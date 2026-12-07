package lines.stamen

import dev.oblac.gart.Gart
import dev.oblac.gart.color.NipponColors
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.gfx.pathOf
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.util.Stopwatch
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * stamen - a few thousand rays leave one point. the page is a lumpy medium, and every lump
 * turns a ray a little. rays that start side by side bunch into veins, and then they cross.
 * I dont draw the veins. they are the places where the lines fall together.
 */
private const val W = 1024
private const val H = 1024
private val SEED = pi("seed", 4)
private val OUT = ps("out", "stamen")
private val SS = pi("ss", 3, 1..4)

private val RAYS = pi("rays", 2600, 100..20000) // 900 is wiry. 7000 is smooth as smoke
private val BEND = pf("bend", 0.13f, 0f..1f)
private val LUMP = pf("lump", 120f, 20f..600f) // lump size, px. 50 is grass, 260 only a few big folds
private val SUNX = pf("sunx", 330f)
private val SUNY = pf("suny", 690f)

private const val DS = 2f
private const val STEPS = 700
private const val HAIR = 0.6f
private const val TONE = 325_000 // rays x alpha

private val GROUND = NipponColors.col195_KON
private val INK = NipponColors.col105_TORINOKO

// the medium

private val shift = SEED * 37.13f
private fun medium(p: Point) = SimplexNoise.noise(p.x / LUMP + shift, p.y / LUMP - shift)

// a ray turns to the side where the medium is higher
private fun ray(from: Point, heading: Float): List<Point> {
    var p = from
    var a = heading
    return List(STEPS) {
        val here = p
        val side = Vec2(-sin(a), cos(a))
        val slope = (medium(p.offset(side)) - medium(p.offset(side * -1f))) / 2f
        a += BEND * slope * DS
        p = p.offset(Vec2(cos(a), sin(a)) * DS)
        here
    }
}

fun main(args: Array<String>) {
    val gart = Gart.of("stamen", W, H)
    val sw = Stopwatch()

    val big = gart.supersampled(SS)
    val c = big.canvas
    c.clear(GROUND)
    c.scale(SS.toFloat(), SS.toFloat())

    val source = Point(SUNX, SUNY)
    val rays = List(RAYS) { pathOf(ray(source, (2 * PI * it / RAYS).toFloat())) }
    val tone = (TONE / RAYS).coerceAtMost(255)
    rays.forEach { c.drawPath(it, strokeOf(INK, HAIR).apply { alpha = tone }) }

    val g = big.downsample(SS)
    gart.saveImage(g, OUT.ensureExtension())
    println("stamen: seed=$SEED, $RAYS rays, ${sw.ms}ms")
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
