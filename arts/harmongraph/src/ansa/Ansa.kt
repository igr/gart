package ansa

import dev.oblac.gart.Gart
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.closedPathOf
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.lerp
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.util.Stopwatch
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Point
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * ansa - a knot that unties itself. it starts as one closed scribble. every point of the line
 * moves inward, and it moves faster where the line bends more. so the loops close up, the
 * tangle turns round, and the last circle shrinks to a dot. I draw the line again each time
 * it gets a bit shorter. two inks only, a soft black and a soft white, and wide diagonal
 * bands where the two swap places.
 */
private const val W = 1024
private const val H = 1024
private val SEED = pi("seed", 11)
private val OUT = ps("out", "ansa")
private val SS = pi("ss", 3, 1..4)

private val WILD = pf("wild", 2.3f, 0f..6f) // how tangled it starts. 0.75 is a blob of plain rings, 4 a heap of loops
private val GAP = pf("gap", 2f, 0.5f..20f) // px from one echo to the next. 1 fills the pockets solid
private val OPEN = pf("open", 0.3f, 0f..2f) // the echoes spread out as the line gets short. 0 keeps them even, 1 empties the middle

private val STRIPES = pi("stripes", 8, 1..40) // diagonal bands, corner to corner. every second one swaps ink and ground
private val TONE = pi("tone", 4, 1..4) // 1 is the hard pair, 4 the softest

private const val HARMONICS = 5
private const val FADE = 0.7f // harmonic k is 1 / k^FADE the size
private const val STEP = 1.5f // px between points
private const val PULL = 0.4f // must stay under 0.5, or the points start to zigzag
private const val MARGIN = 70f
private const val END = 5f // the last circle, px. I stop there

private class Pair(val dark: Int, val light: Int)

private val PAIR = listOf(
    Pair(BwColors.warmBlack1, BwColors.warmPaper),
    Pair(BwColors.inkBlack, BwColors.paperWhite),
    Pair(BwColors.warmBlack2, BwColors.parchment),
    Pair(BwColors.warmBlack3, BwColors.wildSand),
)[TONE - 1]

// the scribble ////

private class Harmonic(val k: Int, val size: Vec2, val phase: Vec2)

// a circle and a few harmonics on it, then stretched to the page
private fun scribble(rnd: Random): List<Point> {
    val harmonics = (2..HARMONICS).map { k ->
        val fade = k.toFloat().pow(FADE)
        val size = Vec2(WILD * rnd.between(0.4f, 1f) / fade, WILD * rnd.between(0.4f, 1f) / fade)
        Harmonic(k, size, Vec2(rnd.between(0f, TAUf), rnd.between(0f, TAUf)))
    }
    val raw = List(6000) {
        val t = (2 * PI * it / 6000).toFloat()
        var x = cos(t)
        var y = sin(t)
        for (h in harmonics) {
            x += h.size.x * cos(h.k * t + h.phase.x)
            y += h.size.y * sin(h.k * t + h.phase.y)
        }
        Point(x, y)
    }
    val x0 = raw.minOf { it.x }
    val x1 = raw.maxOf { it.x }
    val y0 = raw.minOf { it.y }
    val y1 = raw.maxOf { it.y }
    val fit = (W - 2 * MARGIN) / max(x1 - x0, y1 - y0)
    return even(raw.map { Point(W / 2f + (it.x - (x0 + x1) / 2) * fit, H / 2f + (it.y - (y0 + y1) / 2) * fit) })
}

// ---- the flow

private fun length(line: List<Point>): Float {
    var sum = 0f
    for (i in line.indices) sum += line[i].vecTo(line[(i + 1) % line.size]).length()
    return sum
}

// every point goes part of the way to the middle of its two neighbours. a tight bend moves far
private fun relax(line: List<Point>): List<Point> {
    val n = line.size
    return List(n) {
        val p = line[it]
        val a = line[(it + n - 1) % n]
        val b = line[(it + 1) % n]
        Point(p.x + PULL * (a.x + b.x - 2 * p.x), p.y + PULL * (a.y + b.y - 2 * p.y))
    }
}

// back to even spacing. without it the points bunch up in the bends and the line stalls there
private fun even(line: List<Point>): List<Point> {
    val n = line.size
    val run = FloatArray(n + 1)
    for (i in 0 until n) run[i + 1] = run[i] + line[i].vecTo(line[(i + 1) % n]).length()
    val count = max(8, (run[n] / STEP).roundToInt())
    var i = 0
    return List(count) {
        val s = run[n] * it / count
        while (run[i + 1] < s) i++
        lerp(line[i], line[(i + 1) % n], (s - run[i]) / max(run[i + 1] - run[i], 1e-6f))
    }
}

// every second diagonal band. a band is all the points with x + y in one range
private fun bands(): Path {
    val wide = (W + H) / STRIPES.toFloat()
    val p = PathBuilder()
    for (k in 1 until STRIPES step 2) {
        val from = k * wide
        val to = from + wide
        p.moveTo(from, 0f)
        p.lineTo(to, 0f)
        p.lineTo(to - 2 * H, 2f * H)
        p.lineTo(from - 2 * H, 2f * H)
        p.closePath()
    }
    return p.detach()
}

fun main(args: Array<String>) {
    val gart = Gart.of("ansa", W, H)
    val sw = Stopwatch()
    val rnd = seededRandom(SEED)

    val big = gart.supersampled(SS)
    val c = big.canvas
    c.scale(SS.toFloat(), SS.toFloat())

    val first = scribble(rnd)
    val whole = length(first)
    var line = first
    var last = whole
    var steps = 0
    val echoes = ArrayList<List<Point>>()
    while (true) {
        line = relax(line)
        if (++steps % 4 == 0) line = even(line)
        val now = length(line)
        if (now < 2 * PI * END) break
        // an echo is due when the line lost 2 pi GAP, that is a ring GAP px inside the last one
        if (last - now >= GAP * 2 * PI * (whole / now).toDouble().pow(OPEN.toDouble())) {
            echoes += line
            last = now
        }
    }
    val strength = echoes.map { rnd.between(130, 230) } // every echo a bit lighter or darker, or the pockets go flat

    // the whole drawing in one ink on one ground. I do it twice, the second time swapped and only inside the bands
    fun draw(ground: Int, ink: Int) {
        c.drawPaint(fillOf(ground))
        echoes.forEachIndexed { i, echo -> c.drawPath(closedPathOf(echo), strokeOf(ink, 1.1f).apply { alpha = strength[i] }) }
        c.drawPath(closedPathOf(first), strokeOf(ink, 2.6f)) // on top, or the echoes eat it
    }
    draw(PAIR.dark, PAIR.light)
    c.save()
    c.clipPath(bands(), ClipMode.INTERSECT, true)
    draw(PAIR.light, PAIR.dark)
    c.restore()

    val g = big.downsample(SS)
    gart.saveImage(g, OUT.ensureExtension())
    println("ansa: seed=$SEED, ${echoes.size} echoes, $steps steps, ${sw.ms}ms")
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
