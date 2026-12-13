package retro.darts

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.lerp
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.PIf
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tan

private val sunx = pf("sunx", 0.25f, 0f..1f)
private val suny = pf("suny", 0.25f, 0f..1f)
private val rings = pi("rings", 3, 0..8)
private val order = pi("order", 5, 3..7)
private val cut = pi("cut", 2, 1..4)
private val zig = pi("zig", 1, 0..1)
private val reps = pi("reps", 1, 1..12)
private val size = pi("size", 1024, 256..16384)
private val out = ps("out", if (reps == 1) "darts" else "darts-x$reps")

private const val SS = 3
private const val TIP = 0.5f
private val PHI = (1 + sqrt(5f)) / 2
private val REACH = (PHI - TIP) / PHI
private const val T = PIf / 5
private val STAR = List(5) { Vec2.of(it * 2 * T) }

private val paper = RetroColors.white01
private val inkFill = fillOf(RetroColors.black01)
private val redFill = fillOf(RetroColors.red01)

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val turns = turns(order)
    val cell = cell(turns)
    val tw = size / reps
    val th = (tw * cell.y / cell.x).roundToInt()
    val gart = Gart.of("darts", tw * reps, th * reps)
    println(gart)

    val ss = gart.fitSupersample(SS)
    val big = Gartvas(Dimension(tw * ss, th * ss))
    draw(big.canvas, big.d, turns, cell)
    val tile = big.downsample(ss).snapshot()

    val g = gart.gartvas()
    for (i in 0 until reps) for (j in 0 until reps) g.canvas.drawImage(tile, i * tw.toFloat(), j * th.toFloat())

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun draw(c: Canvas, d: Dimension, turns: List<Turn>, cell: Vec2) {
    c.clear(paper)
    val rhombs = rhombs(turns, cell, -2..1)
    val joins = Joins(rhombs)
    val sun = Point(0f, 0f)
    val round = curves(rhombs, joins).filter { it.contains(sun.x, sun.y) }.sortedBy { it.bounds.width }

    c.scale(d.wf / cell.x, d.hf / cell.y)
    c.translate(sunx * cell.x, suny * cell.y)
    c.drawPath(ink(rhombs, joins), inkFill)
    val red = evenOdd(round.take(rings))
    val suns = (-1..1).flatMap { i -> (-1..1).map { j -> Vec2(i * cell.x, j * cell.y) } }
    for (at in if (zig == 1) suns + suns.map { it + cell / 2 } else suns) {
        c.save()
        c.translate(at.x, at.y)
        c.drawPath(red, redFill)
        c.restore()
    }
}

private class Turn(val n1: Int, val n2: Int, val shift: Double)

private typealias Corner = List<Int>

private fun Corner.at(): Point {
    var v = Vec2(0f, 0f)
    forEachIndexed { k, n -> v += STAR[k] * n }
    return Point(v.x, v.y)
}

private fun Corner.step(k: Int): Corner = mapIndexed { i, n -> if (i == k) n + 1 else n }

private data class Edge(val low: Corner, val k: Int)

private fun edge(a: Corner, b: Corner): Edge {
    val k = (0 until 5).first { a[it] != b[it] }
    return Edge(if (a[k] < b[k]) a else b, k)
}

private fun turns(order: Int): List<Turn> {
    val f = generateSequence(1 to 1) { it.second to it.first + it.second }.map { it.first }.take(order + 3).toList()
    val a = f[order - 2]
    val b = f[order - 1]
    val c = f[order]
    val tall = f.drop(zig)
    val crumbs = listOf(0.31e-3, 0.74e-3, 0.12e-3, 0.58e-3)
    val shifts = (crumbs + listOf(-crumbs.sum())).map { cut / 5.0 + it }
    return listOf(
        Turn(2 * b, 0, shifts[0]), Turn(a, tall[order], shifts[1]), Turn(-c, tall[order - 1], shifts[2]),
        Turn(-c, -tall[order - 1], shifts[3]), Turn(a, -tall[order], shifts[4]),
    )
}

private fun cell(turns: List<Turn>): Vec2 {
    var w = 0f
    var h = 0f
    turns.forEachIndexed { k, t ->
        w += t.n1 * STAR[k].x
        h += t.n2 * STAR[k].y
    }
    return Vec2(w, h)
}

private class Rhomb(val a: Arc, val b: Arc)

private class Arc(val round: Corner, ends: List<Corner>, val kite: Boolean) {
    val ends = if (round.at().vecTo(ends[0].at()).cross(round.at().vecTo(ends[1].at())) > 0) ends else ends.reversed()
    fun edge(i: Int) = edge(round, ends[i])
    fun head(i: Int) = if (kite) round else ends[i]
}

private fun Corner.number() = sum() - cut

private fun rhombs(turns: List<Turn>, cell: Vec2, cells: IntRange): List<Rhomb> {
    val w = cell.x.toDouble()
    val h = cell.y.toDouble()
    fun along(k: Int, x: Double, y: Double) = turns[k].n1 * x / w + turns[k].n2 * y / h + turns[k].shift
    val x0 = cells.first * w
    val x1 = (cells.last + 1) * w
    val y0 = cells.first * h
    val y1 = (cells.last + 1) * h

    val res = mutableListOf<Rhomb>()
    for (j in 0 until 5) for (k in j + 1 until 5) {
        val tj = turns[j]
        val tk = turns[k]
        val det = (tj.n1 * tk.n2 - tj.n2 * tk.n1) / (w * h)
        val rj = listOf(along(j, x0, y0), along(j, x1, y0), along(j, x0, y1), along(j, x1, y1))
        val rk = listOf(along(k, x0, y0), along(k, x1, y0), along(k, x0, y1), along(k, x1, y1))
        for (nj in floor(rj.min()).toInt()..ceil(rj.max()).toInt()) for (nk in floor(rk.min()).toInt()..ceil(rk.max()).toInt()) {
            val a = nj - tj.shift
            val b = nk - tk.shift
            val x = (a * tk.n2 / h - b * tj.n2 / h) / det
            val y = (b * tj.n1 / w - a * tk.n1 / w) / det
            if (x !in x0..<x1 || y !in y0..<y1) continue
            val v0 = List(5) { if (it == j) nj else if (it == k) nk else ceil(along(it, x, y)).toInt() }
            val v1 = v0.step(j)
            val v3 = v0.step(k)
            val v2 = v1.step(k)
            res += if (k - j == 1 || k - j == 4) {
                val low = v0.number() == 1
                Rhomb(Arc(if (low) v2 else v0, listOf(v1, v3), true), Arc(if (low) v0 else v2, listOf(v1, v3), false))
            } else {
                Rhomb(Arc(v1, listOf(v0, v2), true), Arc(v3, listOf(v0, v2), true))
            }
        }
    }
    return res
}

private class Joins(rhombs: List<Rhomb>) {
    private val heads = HashMap<Edge, MutableSet<Corner>>()

    init {
        for (r in rhombs) for (a in listOf(r.a, r.b)) for (i in 0..1) heads.getOrPut(a.edge(i)) { mutableSetOf() } += a.head(i)
    }

    fun at(a: Arc, i: Int): Point {
        if (heads.getValue(a.edge(i)).size > 1) return lerp(a.round.at(), a.ends[i].at(), 0.5f)
        return if (a.kite) lerp(a.round.at(), a.ends[i].at(), REACH) else lerp(a.ends[i].at(), a.round.at(), REACH)
    }
}

private fun ink(rhombs: List<Rhomb>, joins: Joins): Path {
    val pb = PathBuilder()
    fun wedge(a: Arc) {
        pb.moveTo(a.round.at()).lineTo(joins.at(a, 0))
        bend(pb, a, 0, joins)
        pb.closePath()
    }
    for (r in rhombs) {
        if (r.a.round.number() % 2 == (5 - cut) % 2) {
            pb.moveTo(joins.at(r.a, 1))
            bend(pb, r.a, 1, joins)
            pb.lineTo(r.a.ends[0].at()).lineTo(joins.at(r.b, 1))
            bend(pb, r.b, 1, joins)
            pb.lineTo(r.b.ends[0].at()).closePath()
        } else {
            wedge(r.a)
            wedge(r.b)
        }
    }
    return pb.detach()
}

private fun curves(rhombs: List<Rhomb>, joins: Joins): List<Path> {
    val arcs = rhombs.flatMap { listOf(it.a, it.b) }
    val byEdge = HashMap<Edge, MutableList<Int>>()
    arcs.forEachIndexed { n, a -> for (i in 0..1) byEdge.getOrPut(a.edge(i)) { mutableListOf() } += n }

    val done = BooleanArray(arcs.size)
    val res = mutableListOf<Path>()
    for (n0 in arcs.indices) {
        if (done[n0]) continue
        val pb = PathBuilder()
        var n = n0
        var enter = 0
        pb.moveTo(joins.at(arcs[n], enter))
        while (true) {
            done[n] = true
            val a = arcs[n]
            bend(pb, a, enter, joins)
            val nxt = byEdge.getValue(a.edge(1 - enter)).firstOrNull { it != n } ?: break
            if (nxt == n0) {
                res += pb.closePath().detach()
                break
            }
            if (done[nxt]) break
            enter = if (arcs[nxt].edge(0) == a.edge(1 - enter)) 0 else 1
            n = nxt
        }
    }
    return res
}

private fun bend(pb: PathBuilder, a: Arc, enter: Int, joins: Joins) {
    val corner = a.round.at()
    val from = joins.at(a, enter)
    val to = joins.at(a, 1 - enter)
    val ua = corner.vecTo(a.ends[enter].at()).normalize()
    val ub = corner.vecTo(a.ends[1 - enter].at()).normalize()
    val arm = 4f / 3 * tan(abs(ua.angleTo(ub)) / 4) * (corner.distanceTo(from) + corner.distanceTo(to)) / 2
    val out = (ub - ua * ua.dot(ub)).normalize() * arm
    val back = (ua - ub * ub.dot(ua)).normalize() * arm
    pb.cubicTo(from.offset(out), to.offset(back), to)
}

private fun evenOdd(paths: List<Path>): Path {
    val pb = PathBuilder()
    paths.forEach { pb.addPath(it) }
    return pb.detach().also { it.fillMode = PathFillMode.EVEN_ODD }
}
