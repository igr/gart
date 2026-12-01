package retro.kites

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.drawBorder
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.radToDeg
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * kites - kites and darts, the tiling that never repeats, grown out of the one point where five
 * kite heads meet. so the whole board turns round that point, and thats the sun. the tiles are
 * never drawn: a kite carries an arc round its head, a dart one round its tip, and the arcs run on
 * from tile to tile into closed curves. a few go round the sun, one inside the other. filled
 * even-odd the lot is lace, and the inner rings are red.
 */
private val sunx = pf("sunx", 0.62f, -1f..2f)
private val suny = pf("suny", 0.58f, -1f..2f)
private val rings = pi("rings", 3, 0..8)            // how many rings round the sun go red
private val edge = pf("edge", 0.05f, 0.01f..0.3f)   // short edge of a kite, page widths
private val size = pi("size", 1024, 256..16384)     // px a side. kites-print.sweep makes it big
private val out = ps("out", "kites")

private const val SS = 3
private const val FRAME = 40f / 1024f
private const val TIP = 0.5f  // dart arc, short edges. a kite arc is PHI - TIP, so both hit a long edge at one spot
private val PHI = (1 + sqrt(5f)) / 2
private const val T = PIf / 5

private val paper = RetroColors.white01
private val inkFill = fillOf(RetroColors.black01)
private val redFill = fillOf(RetroColors.red01)

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("kites", size, size)
    println(gart)

    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    draw(big.canvas, big.d)
    val g = big.downsample(ss)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun draw(c: Canvas, d: Dimension) {
    c.clear(paper)
    val sun = Point(sunx * d.wf, suny * d.hf)
    val reach = listOf(Point(0f, 0f), Point(d.wf, 0f), Point(0f, d.hf), Point(d.wf, d.hf)).maxOf { it.distanceTo(sun) }

    val near = 0.05f * (d.wf / (1024f * SS)) // corners closer than this are one. px of the default canvas
    val curves = curves(board(sun, edge * d.wf, 1.05f * reach, near), near)
    val round = curves.filter { it.contains(sun.x, sun.y) }.sortedBy { it.bounds.width }

    val page = PathBuilder().addRect(Rect.makeWH(d.wf, d.hf)).detach()
    c.drawPath(evenOdd(if (round.size % 2 == 1) curves + listOf(page) else curves), inkFill)
    c.drawPath(evenOdd(round.take(rings)), redFill)
    c.drawBorder(d, FRAME * d.wf, paper)
}

// the tiles

private enum class Kind { KITE, DART }

// head is the kite head or the dart tip. heading is the axis, counterclockwise from 3 oclock
private class Tile(val kind: Kind, val head: Point, val heading: Float, val s: Float)

private fun Point.step(a: Float, len: Float) = Point(x + cos(a) * len, y - sin(a) * len)

private fun Tile.corners(): List<Point> {
    val side = if (kind == Kind.KITE) PHI * s else -PHI * s
    val far = if (kind == Kind.KITE) PHI * s else -s
    return listOf(head, head.step(heading - T, side), head.step(heading, far), head.step(heading + T, side))
}

// five kites round the sun, cut smaller pass by pass. an odd pass leaves five dart tips there,
// so the count stays even
private fun board(sun: Point, s: Float, reach: Float, near: Float): List<Tile> {
    var n = 0
    while (s * PHI.pow(n) * PHI * cos(T / 2) < reach) n += 2
    var tiles = (0 until 5).map { Tile(Kind.KITE, sun, PIf / 2 + T + it * 2 * T, s * PHI.pow(n)) }
    repeat(n) { tiles = deflate(tiles, near) }
    return tiles
}

// a dart sticks out over the edge of the tile it comes from, so the neighbour makes it too
private fun deflate(tiles: List<Tile>, near: Float): List<Tile> {
    val next = mutableListOf<Tile>()
    for (t in tiles) {
        val s = t.s / PHI
        if (t.kind == Kind.DART) {
            next += Tile(Kind.KITE, t.head, t.heading + 5 * T, s)
            for (sign in intArrayOf(1, -1)) {
                val a = t.heading - 4 * T * sign
                next += Tile(Kind.DART, t.head.step(a, PHI * t.s), a, s)
            }
        } else {
            for (sign in intArrayOf(1, -1)) {
                next += Tile(Kind.DART, t.head, t.heading - 4 * T * sign, s)
                next += Tile(Kind.KITE, t.head.step(t.heading - T * sign, PHI * t.s), t.heading + 3 * T * sign, s)
            }
        }
    }
    val seen = Corners(near)
    return next.distinctBy { listOf(it.kind, seen.id(it.head), seen.id(it.corners()[2])) }
}

private class Corners(private val near: Float) {
    val at = mutableListOf<Point>()
    private val cells = HashMap<Long, MutableList<Int>>()

    fun id(p: Point): Int {
        val cx = floor(p.x).toLong()
        val cy = floor(p.y).toLong()
        for (dx in -1..1) for (dy in -1..1) {
            cells[(cx + dx) * 1_000_003L + cy + dy]?.forEach { if (at[it].distanceTo(p) < near) return it }
        }
        at += p
        cells.getOrPut(cx * 1_000_003L + cy) { mutableListOf() } += at.size - 1
        return at.size - 1
    }
}

// the curves

// a long edge has a kite head or a dart side at one end, and both arcs cross it the same
// distance from there. so walking from tile to tile over the long edges closes the curve.
// curves that run off the board stay open and are dropped, theyre all well off the page
private fun curves(tiles: List<Tile>, near: Float): List<Path> {
    val ids = Corners(near)
    val corner = tiles.map { t -> t.corners().map { ids.id(it) } }
    // the long edge from the head of tile i to its side
    fun key(i: Int, side: Int): Long {
        val a = corner[i][0]
        val b = corner[i][side]
        return minOf(a, b) * 1_000_003L + maxOf(a, b)
    }
    val byEdge = HashMap<Long, MutableList<Int>>()
    for (i in tiles.indices) for (side in intArrayOf(1, 3)) byEdge.getOrPut(key(i, side)) { mutableListOf() } += i

    val done = BooleanArray(tiles.size)
    val res = mutableListOf<Path>()
    for (i0 in tiles.indices) {
        if (done[i0]) continue
        val pb = PathBuilder()
        var i = i0
        var enter = 1
        while (true) {
            done[i] = true
            val leave = 4 - enter
            arc(pb, tiles[i], ids.at[corner[i][0]], ids.at[corner[i][enter]], ids.at[corner[i][leave]], i == i0)
            val nxt = byEdge.getValue(key(i, leave)).firstOrNull { it != i } ?: break
            if (nxt == i0) {
                res += pb.closePath().detach()
                break
            }
            if (done[nxt]) break
            enter = if (key(nxt, 1) == key(i, leave)) 1 else 3
            i = nxt
        }
    }
    return res
}

// round the head from the edge toward one side to the edge toward the other, the short way
private fun arc(pb: PathBuilder, t: Tile, head: Point, from: Point, to: Point, first: Boolean) {
    val r = if (t.kind == Kind.KITE) (PHI - TIP) * t.s else TIP * t.s
    val a = head.vecTo(from)
    val b = head.vecTo(to)
    val start = atan2(a.y, a.x)
    var sweep = atan2(b.y, b.x) - start
    if (sweep > PIf) sweep -= 2 * PIf
    if (sweep < -PIf) sweep += 2 * PIf
    if (first) pb.moveTo(head.offset(a.normalize() * r))
    pb.arcTo(Rect.makeLTRB(head.x - r, head.y - r, head.x + r, head.y + r), radToDeg(start), radToDeg(sweep), false)
}

private fun evenOdd(paths: List<Path>): Path {
    val pb = PathBuilder()
    paths.forEach { pb.addPath(it) }
    return pb.detach().also { it.fillMode = PathFillMode.EVEN_ODD }
}
