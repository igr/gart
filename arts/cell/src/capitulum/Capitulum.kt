package capitulum

import dev.oblac.gart.Gart
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.color.lumOf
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
import dev.oblac.gart.math.GOLDEN_ANGLEf
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.fibonacci
import dev.oblac.gart.math.rndGaussian
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.util.Stopwatch
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Point
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * capitulum - a flower head that grows at its rim. the seeds come one by one, each a golden
 * angle round from the last one and a bit further out. a new seed touches two older seeds and
 * takes the colour of one of them, a little off. so the colours run out along the spirals, and
 * where the spirals change hands the streaks turn.
 *
 * two looks. whirl runs off the page and its seeds grow on the way out. dahlia is a plain disc
 * where a seed takes either parent, so the colours stay in blotches.
 *
 * run: ./gradlew :arts:cell:classes :arts:cell:writeClasspath -q
 *      java @arts/cell/build/classpath.txt -Dheadless=1 capitulum.CapitulumKt
 */
private const val W = 1024
private const val H = 1024
private val SEED = pi("seed", 1)
private val SS = pi("ss", 2, 1..4)
private val LOOK = ps("look", "whirl").also { require(it == "whirl" || it == "dahlia") { "look must be whirl or dahlia" } }
private val DAHLIA = LOOK == "dahlia" // a look is only a set of knob values, all of them below
private val OUT = ps("out", if (DAHLIA) "capitulum-dahlia" else "capitulum")

private val SEEDS = pi("seeds", if (DAHLIA) 9000 else 12000, 500..300_000)
private val REACH = pf("reach", if (DAHLIA) 0.45f else 0.75f, 0.1f..2f)
private val SWELL = pf("swell", if (DAHLIA) 0.5f else 0.7f, 0.5f..1f)
private val LEAN = pf("lean", if (DAHLIA) 0.5f else 0.8f, 0f..1f) // chance that a seed takes the nearer of its two parents. 0.5 is blotches
private val CROWD = pi("crowd", if (DAHLIA) 120 else 60, 1..5000) // the first seeds get a colour by chance
private val DRIFT = pf("drift", 0.02f, 0f..0.2f) // how far a seed's colour slips from its parent's
private val CX = pf("cx", 0.5f, -1f..2f)
private val CY = pf("cy", 0.5f, -1f..2f)
private val PALN = pi("pal", if (DAHLIA) 1 else 124, 1..258)

private const val LONG = 1.52f
private const val FAT = 1.27f
private const val RIM = 0.085f

private val PAL = Palettes.coolPalette(PALN)
private val GROUND = PAL.darkest()
private val FLAT = lumOf(PAL.lightest()) <= lumOf(GROUND) + 40
private val INKS = PAL.filter { if (FLAT) it != GROUND else lumOf(it) > lumOf(GROUND) + 40 }

private val FIB = fibonacci().drop(1).takeWhile { it <= SEEDS }.toList()

private class Seed(val at: Point, val ink: Float, val room: Float)

private fun slipped(ink: Float, rnd: Random): Float {
    val t = ink + rnd.rndGaussian(0f, DRIFT)
    return (if (t < 0f) -t else if (t > 1f) 2f - t else t).coerceIn(0f, 1f)
}

private fun inkFor(at: Point, seeds: List<Seed>, rnd: Random): Float {
    if (seeds.size < CROWD) return rnd.nextFloat()
    var near: Seed? = null
    var next: Seed? = null
    for (back in FIB) {
        if (back > seeds.size) break
        val old = seeds[seeds.size - back]
        val d = old.at.distanceTo(at)
        if (near == null || d < near.at.distanceTo(at)) {
            next = near
            near = old
        } else if (next == null || d < next.at.distanceTo(at)) {
            next = old
        }
    }
    val parent = if (next == null || rnd.nextFloat() < LEAN) near!! else next
    return slipped(parent.ink, rnd)
}

private val fill = fillOf(GROUND)
private val rim = strokeOf(GROUND, 1f)

private fun draw(c: Canvas, seed: Seed, mid: Point) {
    val long = seed.room * LONG
    if (seed.at.x < -long || seed.at.y < -long || seed.at.x > W + long || seed.at.y > H + long) return
    val fat = seed.room * FAT
    c.save()
    c.translate(seed.at.x, seed.at.y)
    c.rotate(Math.toDegrees(atan2(seed.at.y - mid.y, seed.at.x - mid.x).toDouble()).toFloat())
    val lens = PathBuilder()
        .moveTo(-long * 0.6f, 0f)
        .quadTo(-long * 0.1f, fat * 0.62f, long * 0.4f, 0f)
        .quadTo(-long * 0.1f, -fat * 0.62f, -long * 0.6f, 0f)
        .closePath()
        .detach()
    fill.color = INKS.sampleOklab(seed.ink)
    rim.strokeWidth = seed.room * RIM
    c.drawPath(lens, fill)
    c.drawPath(lens, rim)
    c.restore()
}

fun main(args: Array<String>) {
    val gart = Gart.of("capitulum", W, H)
    val sw = Stopwatch()
    val rnd = seededRandom(SEED)

    val mid = Point(CX * W, CY * H)
    val step = REACH * W / SEEDS.toFloat().pow(SWELL)
    val seeds = ArrayList<Seed>(SEEDS)
    for (n in 1..SEEDS) {
        val r = step * n.toFloat().pow(SWELL)
        val at = Point(mid.x + cos(n * GOLDEN_ANGLEf) * r, mid.y + sin(n * GOLDEN_ANGLEf) * r)
        val room = step * sqrt(2f * PIf * SWELL) * n.toFloat().pow(SWELL - 0.5f)
        seeds += Seed(at, inkFor(at, seeds, rnd), room)
    }

    val big = gart.supersampled(SS)
    val c = big.canvas
    c.clear(GROUND)
    c.scale(SS.toFloat(), SS.toFloat())
    // rim first, so the inner seeds lie on the outer ones
    for (seed in seeds.asReversed()) draw(c, seed, mid)

    val g = big.downsample(SS)
    gart.saveImage(g, OUT.ensureExtension())
    println("capitulum: seed=$SEED, $SEEDS seeds, ${sw.ms}ms")
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
