package pixelmania.aestus

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.gfx.toClosedPath
import dev.oblac.gart.gfx.toPath
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.rndf
import dev.oblac.gart.math.rndi
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.noise.poissonDiskSamplingNoise
import dev.oblac.gart.smooth.chaikinSmooth
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Path
import org.jetbrains.skia.Point
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private val size = pi("size", 1656, 256..16384)
private val high = pi("high", 1024, 256..8192)
private val left = pf("left", 0f, 0f..W)
private val wide = pf("wide", W, 64f..W)
private val seed = pi("seed", 638)
private val more = pi("more", 50)
private val out = ps("out", "aestus")

// px under the line of a wave
private val first = pf("first", 36f, 0f..2000f)
private val peak = pf("peak", 172f, 0f..2000f)
private val last = pf("last", 360f, 1f..4000f)
private val stray = pf("stray", 62f, 0f..400f) // scatters the colour
private val loose = pf("loose", 15f, 0f..200f) // and the size
private val room = pf("room", 150f, 40f..4000f) // px² a dot

private const val W = 1656f
private const val STEP = 281.6f
private const val BAND = 10f
private const val EDGE = 30f
private const val SS = 3

private val inks = ps("pal", "heat")
private val bw = inks == "bw"
private val pal = when (inks) {
    "heat" -> Palettes.cool24.expand(10).pick(7, 6, 5, 4, 3, 2, 0)
    "lagoon" -> Palette(0xFF0F3550, 0xFF1F7A86, 0xFF8FD0B4, 0xFFF2E6B8, 0xFFF5C49A, 0xFFF2A183, 0xFFE97C6A)
    "bw" -> Palette(IntArray(7) { if (it < 6) BwColors.stoneBlack else BwColors.stoneWhite })
    else -> error("no palette $inks, there is heat, lagoon and bw")
}
private val waveInk = pal[0]
private val groundInk = pal[6]
private val ramp = pal.pick(0, 1, 2, 3, 4, 5)

fun main(args: Array<String>) {
    require(first < peak && peak < last) { "first, peak and last must go up, they are $first, $peak, $last" }
    val headless = detectHeadlessFlags(args)
    val k = size / maxOf(wide, high.toFloat())
    val gart = Gart.of("aestus", (wide * k).roundToInt(), (high * k).roundToInt())
    println(gart)

    val waves = roll()
    val dots = settle(waves)

    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    big.canvas.scale(k * ss, k * ss)
    big.canvas.translate(-left, 0f)
    draw(big.canvas, waves, dots)
    val g = big.downsample(ss)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private val waveSeeds = listOf(905491601, -263024123, 827260705, 768927147, 2011734682)

private class Wave(knots: List<Point>) {
    val line = chaikinSmooth(knots, 7)

    private fun piece(x: Float): Int {
        val i = line.binarySearch { it.x.compareTo(x) }
        return (if (i < 0) -i - 2 else i).coerceIn(0, line.size - 2)
    }

    private fun slope(x: Float): Float {
        val i = piece(x)
        return line[i].vecTo(line[i + 1]).let { it.y / it.x }
    }

    fun y(x: Float) = line[piece(x)].let { it.y + slope(x) * (x - it.x) }

    fun depth(at: Point) = at.y - y(at.x)

    fun foot(at: Point): Point {
        var x = at.x
        repeat(3) {
            val s = slope(x)
            x += (at.x - x + (at.y - y(x)) * s) / (1 + s * s)
        }
        return Point(x, y(x))
    }

    fun below(dy: Float): Path = buildList {
        add(Point(-EDGE, y(-EDGE) + dy))
        line.forEach { add(Point(it.x, it.y + dy)) }
        add(Point(W + EDGE, y(W + EDGE) + dy))
        add(Point(W + EDGE, high + 1000f))
        add(Point(-EDGE, high + 1000f))
    }.toClosedPath()
}

private fun roll(): List<Wave> {
    val height = seededRandom(seed).rndf(100f, 200f)
    val arc = { x: Float -> height * x * (0.7f - x) / 0.1225f }
    return List(ceil(high / 256f).toInt() + 2) { i ->
        val rnd = seededRandom(seed + waveSeeds.getOrElse(i - 1) { more + it })
        Wave(knots(rnd, arc).map { Point(it.x * W, STEP * (i - 2) - it.y) })
    }
}

private fun knots(rnd: Random, arc: (Float) -> Float): List<Point> {
    val free = (1..20).toMutableList()
    val hills = List(rnd.rndi(3, 5)) {
        val pick = free.removeAt(rnd.rndi(free.size))
        free.removeAll { abs(it - pick) <= 2 }
        pick / 22f
    }.sorted()

    fun valley(from: Float, to: Float, deep: Float): Point {
        val x = ((from + to) / 2 + (to - from) * rnd.rndf(-0.15f, 0.15f)).coerceIn(from + 0.02f, to - 0.02f)
        return Point(x, arc(x) - rnd.rndf(40f, deep))
    }

    val knots = mutableListOf(Point(0f, 0f))
    for (x in hills) {
        val hill = Point(x, arc(x) + rnd.rndf(60f, 160f)) // before its valley, or the seeds give other waves
        knots += valley(knots.last().x, x, 190f)
        knots += hill
    }
    knots += valley(knots.last().x, 1f, 120f)
    knots += Point(1f, arc(1f))
    return knots
}

private const val RAYS = 180
private const val START = 0.615f // by measure, a dot ends up with the room i asked for
private const val ROUNDS = 100

private val rays = List(RAYS) { Vec2(cos(it * TAUf / RAYS), sin(it * TAUf / RAYS)) }
private val sight = 3 * sqrt(room)

private class Dot(val id: Int, val gap: Int, var at: Point) {
    var near: List<Dot> = emptyList()
    val cell = FloatArray(RAYS)
    val ground = FloatArray(RAYS)
}

private fun look(dots: List<Dot>, waves: List<Wave>) {
    val squares = dots.groupBy { square(it.at) }
    dots.parallelStream().forEach { d ->
        val (sx, sy) = square(d.at)
        d.near = (sy - 1..sy + 1).flatMap { y -> (sx - 1..sx + 1).flatMap { x -> squares[x to y].orEmpty() } }
            .filter { it !== d && it.gap == d.gap && it.at.distanceTo(d.at) < sight }
        d.ground.fill(sight / 2)
        for (o in d.near) wall(d.ground, d.at.vecTo(o.at)) { it / 2 }

        d.ground.copyInto(d.cell)
        for (i in d.gap..min(d.gap + 1, waves.size - 1)) wall(d.cell, d.at.vecTo(waves[i].foot(d.at))) { it - BAND }
        wall(d.cell, Vec2(-EDGE - d.at.x, 0f)) { it }
        wall(d.cell, Vec2(W + EDGE - d.at.x, 0f)) { it }
        wall(d.cell, Vec2(0f, -EDGE - d.at.y)) { it }
        wall(d.cell, Vec2(0f, high + EDGE - d.at.y)) { it }
    }
}

private fun square(at: Point) = (at.x / sight).toInt() to (at.y / sight).toInt()

private fun wall(cell: FloatArray, way: Vec2, before: (Float) -> Float) {
    val length = way.length()
    if (length == 0f) return
    val far = before(length).coerceAtLeast(0f)
    for (i in cell.indices) {
        val c = (way.x * rays[i].x + way.y * rays[i].y) / length
        if (c > 0.01f) cell[i] = min(cell[i], far / c)
    }
}

private fun settle(waves: List<Wave>): List<Dot> {
    val rnd = seededRandom(seed)
    val page = Dimension((W + 2 * EDGE).toInt(), high + (2 * EDGE).toInt())
    val dots = poissonDiskSamplingNoise(page, sqrt(room * START), rnd)
        .map { Point(it.x - EDGE, it.y - EDGE) }
        .mapNotNull { at ->
            val gap = waves.indexOfLast { it.depth(at) >= 0 }
            if (gap < 0 || waves.any { it.foot(at).distanceTo(at) < BAND + 1 }) null else gap to at
        }
        .mapIndexed { i, (gap, at) -> Dot(i, gap, at) }

    repeat(ROUNDS) { round ->
        look(dots, waves)
        val push = if (round < ROUNDS * 4 / 5) 1.6f else 1f
        for (d in dots) d.at = middle(d.at, d.cell, push)
    }
    look(dots, waves)
    return dots
}

private fun middle(at: Point, cell: FloatArray, push: Float): Point {
    var x = 0f
    var y = 0f
    var area = 0f
    for (i in cell.indices) {
        val r = cell[i]
        x += r * r * r * rays[i].x
        y += r * r * r * rays[i].y
        area += r * r
    }
    if (area == 0f) return at
    val f = push * 2 / 3 / area
    return Point(at.x + x * f, at.y + y * f)
}

private fun radius(cell: FloatArray, share: Float): Float {
    val want = share * cell.sumOf { (it * it).toDouble() }
    var lo = 0f
    var hi = cell.max()
    repeat(18) {
        val r = (lo + hi) / 2
        if (cell.sumOf { min(r, it).toDouble().pow(2) } < want) lo = r else hi = r
    }
    return hi
}

private fun scatter(dots: List<Dot>, rnd: Random): FloatArray {
    val n = FloatArray(dots.size) { rnd.nextFloat() }
    repeat(4) {
        val apart = dots.map { d -> n[d.id] - if (d.near.isEmpty()) 0f else d.near.map { n[it.id] }.average().toFloat() }
        dots.indices.sortedBy { apart[it] }.forEachIndexed { rank, i -> n[i] = (rank + 0.5f) / n.size - 0.5f }
    }
    return n
}

private fun ink(depth: Float) = when {
    bw -> (last - depth) / (last - first)
    depth < peak -> (depth - first) / (peak - first)
    else -> (last - depth) / (last - peak)
}.coerceIn(0f, 1f)

private val turn = if (bw) first - loose / 2 else peak // where the ground changes
private val solid = if (bw) 0.999f else 0.95f
private val spill = if (bw) SEAM else 0f
private const val SEAM = 0.3f // without it hairlines show between full cells
private const val TURN = 40f

private fun tint(depth: Float): Int {
    val t = ((depth - first) / (last - first)).coerceIn(0f, 1f)
    return ramp.sampleOklab(0.05f + 0.91f * t.pow(1.3f))
}

private fun Point.shape(reach: (Int) -> Float) =
    rays.mapIndexed { i, ray -> Point(x + ray.x * reach(i), y + ray.y * reach(i)) }.toClosedPath()

private fun draw(c: Canvas, waves: List<Wave>, dots: List<Dot>) {
    val rnd = seededRandom(seed + 1)
    val colourOff = scatter(dots, rnd)
    val sizeOff = scatter(dots, rnd)
    val gaps = dots.groupBy { it.gap }

    c.clear(groundInk)
    waves.forEachIndexed { i, wave ->
        c.drawPath(wave.below(0f), fillOf(waveInk))
        c.drawPath(wave.below(turn), fillOf(groundInk))

        val full = mutableListOf<() -> Unit>()
        val rest = mutableListOf<() -> Unit>()
        for (d in gaps[i].orEmpty()) {
            val depth = wave.depth(d.at)
            val share = ink(depth + loose * sizeOff[d.id])
            val colour = fillOf(tint(depth + stray * colourOff[d.id]))
            val ground = { d.at.shape { d.ground[it] + SEAM } }

            if (share > solid) {
                full += { c.drawPath(ground(), colour) }
                continue
            }
            if (abs(depth - turn) < TURN) c.drawPath(ground(), fillOf(if (depth < turn) waveInk else groundInk))
            if (share == 0f) continue
            val r = radius(d.cell, share)
            rest += {
                if (r <= d.cell.min()) c.drawCircle(d.at.x, d.at.y, r, colour)
                else c.drawPath(d.at.shape { min(r, d.cell[it] + spill) }, colour)
            }
        }
        full.forEach { it() }
        rest.forEach { it() }

        c.drawPath(wave.line.toPath(), strokeOf(waveInk, 2 * BAND))
    }
}
