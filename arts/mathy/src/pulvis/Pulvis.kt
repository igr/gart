package pulvis

import dev.oblac.gart.Gart
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.drawCircle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.mix
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.util.Stopwatch
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Point
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/*
 * pulvis - sand on a plate that shakes. a grain jumps as long as the plate moves under it. the
 * plate has lines that stay still, and thats where every grain ends up. I never draw a line,
 * only grains. the plate rings one tone in one corner and another tone in the far corner, so
 * the figure changes on the way across. the grains that land in one round patch are red.
 *
 * sixteen plates on a sheet, no two alike. one slow tide runs under all of them. where it is strong
 * the sand is down to hairlines, where it is weak the lines stay thick and dusty. so thick and thin
 * go on from plate to plate, right over the gaps.
 *
 * run: ./gradlew :arts:mathy:classes :arts:mathy:writeClasspath -q
 *      java @arts/mathy/build/classpath.txt -Dheadless=1 pulvis.PulvisKt
 *      -Dside=1 is one plate by itself
 */
private val SIDE = pi("side", 4, 1..5) // plates a side. at 6 i run out of tones
private val ALONE = SIDE == 1
private val SIZE = pi("size", if (ALONE) 1024 else 2048, 256..16384) // px a side. pulvis-print.sweep makes it big
private val SEED = pi("seed", 1)
private val OUT = ps("out", "pulvis")
private val SS = pi("ss", 2, 1..4)

private val GRAINS = pi("grains", if (ALONE) 240_000 else 130_000, 1000..2_000_000) // a plate
private val JUMPS = pi("jumps", 50, 0..400) // how long the plate shakes. 10 is fog, 200 is hairlines and bare plate
private val KICK = pf("kick", 0.035f, 0.001f..0.2f) // the longest jump, in plates. over 0.1 the grains leap across lines
private val FLOW = pf("flow", if (ALONE) 0f else 0.8f, 0f..2f) // how strong the tide is. 0 is each plate for itself, 1.5 is fog

// the sheet is 1 wide, px come in only when a grain is drawn. so the tide and the sand dont care about the size
private val EDGE = if (ALONE) 102f / 1024 else 0.07f
private const val GAP = 0.028f
private val PLATE = (1 - 2 * EDGE - (SIDE - 1) * GAP) / SIDE
private const val SUN = 0.134f // radius of the red patch, in plates
private val GRAIN = 0.6f * (SIZE / (if (ALONE) 1024f else 2048f)) // px, 0.6 at the default size

private val GROUND = BwColors.warmBlack0
private val SAND = BwColors.parchment
private val RED = Palettes.cool1[8]

// one tone of a square plate. n and m count the still lines each way
private data class Tone(val n: Int, val m: Int) {
    val pitch = hypot(n.toFloat(), m.toFloat())
    fun at(p: Point) = cos(n * PIf * p.x) * cos(m * PIf * p.y) - cos(m * PIf * p.x) * cos(n * PIf * p.y)
}

// two tones and a red patch, all of it rolled
private class Plate(private val rnd: Random, private val corner: Point) {
    private val n1 = rnd.between(2, 6)
    val low = Tone(n1, n1 + rnd.between(1, 5))
    private val n2 = rnd.between(3, 8)
    val high = Tone(n2, n2 + rnd.between(2, 6))
    val sun = Point(rnd.between(0.3f, 0.7f), rnd.between(0.3f, 0.7f))

    // how hard the plate moves at p. the low tone owns the top left corner, the high one the bottom right
    fun shake(p: Point): Float {
        val t = (p.x + p.y) / 2
        return abs((1 - t) * low.at(p) + t * high.at(p))
    }

    // a fine tone pulls the sand in faster than a coarse one. the sheet takes that out, then says itself how hard
    private fun force(p: Point): Float {
        if (FLOW == 0f) return KICK
        val t = (p.x + p.y) / 2
        val even = 10f / mix(low.pitch, high.pitch, t)
        return KICK * even * tide(onSheet(p))
    }

    private fun onSheet(p: Point) = Point(corner.x + p.x * PLATE, corner.y + p.y * PLATE)

    // one common tone is enough to look like the same plate twice
    fun like(o: Plate) = low == o.low || high == o.high || sun.vecTo(o.sun).length() < 0.07f

    // where every grain ends up
    fun settle() = List(GRAINS) {
        var p = Point(rnd.nextFloat(), rnd.nextFloat())
        repeat(JUMPS) {
            val turn = rnd.between(0f, TAUf)
            val far = shake(p) * force(p)
            // a grain at the rim stays on the plate
            p = Point((p.x + cos(turn) * far).coerceIn(0f, 1f), (p.y + sin(turn) * far).coerceIn(0f, 1f))
        }
        p
    }

    fun draw(c: Canvas, grains: List<Point>) {
        val sand = fillOf(SAND).apply { alpha = 150 }
        val red = fillOf(RED).apply { alpha = 200 }
        for (p in grains) {
            val ink = if (sun.vecTo(p).length() < SUN) red else sand
            val at = onSheet(p)
            c.drawCircle(Point(at.x * SIZE, at.y * SIZE), GRAIN, ink)
        }
    }
}

// a wide bent band or two across the whole sheet. under 1 the sand stays thick, over 1 it runs to hairlines
private val phase = seededRandom(SEED + 7).nextFloat() * TAUf
private fun tide(at: Point): Float {
    val bend = 0.16f * sin(at.x * 5f + phase) + 0.07f * sin(at.y * 9f - phase)
    return exp(FLOW * (0.95f * sin((at.x * 0.55f + at.y + bend) * 1.25f * TAUf + phase) - 0.25f))
}

// the seeds go up from the first one, a plate that looks like an earlier one is out
private fun plates(): List<Plate> {
    val plates = mutableListOf<Plate>()
    var seed = SEED
    while (plates.size < SIDE * SIDE) {
        check(seed < SEED + 100_000) { "no $SIDE x $SIDE different plates" }
        val i = plates.size
        val corner = Point(EDGE + i % SIDE * (PLATE + GAP), EDGE + i / SIDE * (PLATE + GAP))
        val plate = Plate(seededRandom(seed++), corner)
        if (plates.none { plate.like(it) }) plates += plate
    }
    return plates
}

fun main(args: Array<String>) {
    val gart = Gart.of("pulvis", SIZE, SIZE)
    val sw = Stopwatch()

    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    val c = big.canvas
    c.clear(GROUND)
    c.scale(ss.toFloat(), ss.toFloat())

    val plates = plates()
    // each plate rolls its own dice, so they can all shake at once
    val sand = plates.parallelStream().map { it.settle() }.toList()
    plates.forEachIndexed { i, plate -> plate.draw(c, sand[i]) }

    val g = big.downsample(ss)
    gart.saveImage(g, OUT.ensureExtension())
    println("pulvis: seed=$SEED, tones ${plates.joinToString { "${it.low.n}:${it.low.m}+${it.high.n}:${it.high.m}" }}, ${sw.ms}ms")
    if (detectHeadlessFlags(args)) return

    // the sheet is taller than my screen, so the window gets it at half
    val view = if (SIZE > 1400 && SIZE % 2 == 0) g.downsample(2) else g
    gart.window(view.d).showImage(view)
}
