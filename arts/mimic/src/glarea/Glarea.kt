package glarea

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.gradientOf
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.blurPaint
import dev.oblac.gart.gfx.closedPathOf
import dev.oblac.gart.gfx.drawCircle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.lerp
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.ISO_RATIO
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.shortSide
import dev.oblac.gart.pixels.forEachPixelInConvexPolygon
import dev.oblac.gart.util.Stopwatch
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.Color
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * glarea - a terrazzo floor. stone chips in coloured cement, ground flat and polished.
 *
 * brass strips cut the floor into fields: wide arcs from a centre far off the floor, a medallion in
 * two rings, and a band along the walls. the medallion is a daisy wheel: circles through its middle,
 * and each spot takes the mix of how many circles cover it. each field has its own mix, a cement
 * colour and a set of chip colours, and its own biggest chip.
 *
 * the chips go in big first. each chip is a random convex stone. it goes in only where it is clear
 * of the other chips and of the brass. the gaps fill with smaller stones, down to sand, and the
 * cement shows between them. a window shows faintly in the polish.
 */

private const val H = 2000
private val W = shortSide(H, ISO_RATIO)
private val SEED = pi("seed", 1)
private val OUT = ps("out", "glarea")
private val SS = pi("ss", 3, 1..4)

private val BANDS = pf("bands", 0.13f, 0.04f..0.4f) // mean band width
private val BORDER = pf("border", 0.05f, 0f..0.2f) // the band along the walls. 0 is none
private val WALL = BORDER * W

private const val PETALS = 8
private const val STRIP = 4.5f
private const val TRIES = 1.3f
private const val SAND = 0.5f

// the colours

private val RED = 0xFF9C3B2B.toInt()
private val ROSE = 0xFFE7B09E.toInt()
private val VERDE = 0xFF5D8A6B.toInt()
private val GOLD = 0xFFDDB45C.toInt()
private val BRASS = 0xFFC79D49.toInt()
private val BRASS_EDGE = 0xFF3E3020.toInt()

private class Mix(val binder: Int, val chips: Palette, val top: Float)

private val SALT = Mix(BwColors.cementCream, Palette.of(BwColors.stoneWhite, BwColors.stoneWhite, BwColors.stoneGray, BwColors.stoneDark, BwColors.stoneBlack), 30f)
private val ROSSO = Mix(0xFFDBA390.toInt(), Palette.of(BwColors.stoneWhite, RED, ROSE, ROSE, BwColors.stoneGray), 40f)
private val BOSCO = Mix(0xFF34584C.toInt(), Palette.of(BwColors.stoneWhite, VERDE, VERDE, BwColors.stoneBlack, BwColors.stoneGray), 28f)
private val NOTTE = Mix(BwColors.cementBlack, Palette.of(BwColors.stoneWhite, BwColors.stoneGray, GOLD, BwColors.stoneDark), 18f)
private val COTTO = Mix(0xFFB35A3B.toInt(), Palette.of(BwColors.stoneWhite, ROSE, RED, 0xFF6E2E22.toInt()), 85f)
private val OCRA = Mix(0xFFD4A04B.toInt(), Palette.of(BwColors.stoneWhite, BwColors.stoneWhite, 0xFF7A5230.toInt(), BwColors.stoneBlack), 16f)
private val BIANCO = Mix(BwColors.cementWhite, Palette.of(BwColors.stoneWhite, BwColors.stoneGray, BwColors.stoneGray, BwColors.stoneLight), 14f)

// the design ////////

private const val M = 100 // the medallion: M + how many circles cover the spot. 0 is the disc, 4 and up count as 4
private const val HALO = 400
private const val BAND = 500
private const val EDGE = 900

private class Design(rnd: Random) {
    val hub = Point(W * rnd.between(0.36f, 0.64f), H * rnd.between(0.28f, 0.42f))
    val rot = -PIf / 2f + (if (rnd.nextBoolean()) 0f else PIf / PETALS)
    val disc = W * rnd.between(0.25f, 0.3f) * 1.08f
    val halo = floatArrayOf(disc, disc + W * 0.035f, disc + W * 0.035f + W * 0.07f)
    val petal = disc * 0.48f
    // where the circles of the wheel sit, seen from the hub
    val spokes = List(PETALS) {
        val a = rot + it * TAUf / PETALS
        Vec2(petal * cos(a), petal * sin(a))
    }

    // the arcs come from far off the floor, so they sweep across it
    val pivot = Point(W * rnd.between(-0.8f, 1.8f), H * rnd.between(1.25f, 1.7f))
    val radii: FloatArray = run {
        val near = dist(pivot, Point(pivot.x.coerceIn(0f, W.toFloat()), pivot.y.coerceIn(0f, H.toFloat())))
        val far = listOf(Point(0f, 0f), Point(W.toFloat(), 0f), Point(0f, H.toFloat()), Point(W.toFloat(), H.toFloat())).maxOf { dist(pivot, it) }
        val rs = mutableListOf(near - 1f)
        while (rs.last() < far) rs += rs.last() + W * BANDS * rnd.between(0.4f, 1.6f)
        rs.toFloatArray()
    }

    fun field(at: Point): Int {
        if (at.x < WALL || at.y < WALL || at.x > W - WALL || at.y > H - WALL) return EDGE
        val v = hub.vecTo(at)
        val d = v.length()
        if (d < halo[0]) return medallion(v)
        for (j in 1 until halo.size) if (d < halo[j]) return HALO + j - 1
        val e = dist(at, pivot)
        var k = 0
        while (k < radii.size - 1 && e >= radii[k + 1]) k++
        return BAND + k
    }

    fun medallion(v: Vec2) = M + min(spokes.count { (v - it).length() < petal }, 4)
    fun petals(): List<Path> = spokes.map { circle(hub.offset(it), petal) }
}

// exact sqrt on purpose. the lib dist is the fast one and shifts every chip
private fun dist(a: Point, b: Point) = a.vecTo(b).length()

private fun circle(at: Point, r: Float) = PathBuilder().addCircle(at.x, at.y, r, PathDirection.CLOCKWISE).detach()

private fun mixes(d: Design, rnd: Random): Map<Int, Mix> {
    val m = HashMap<Int, Mix>()
    // the wheel by circle count: none is the disc, one is dark, two light, then the accents
    m[M] = BIANCO
    m[M + 1] = NOTTE
    m[M + 2] = OCRA
    m[M + 3] = BOSCO
    m[M + 4] = ROSSO
    m[HALO] = NOTTE
    m[HALO + 1] = COTTO
    m[EDGE] = NOTTE

    val accents = listOf(ROSSO, BOSCO, COTTO)
    val off = rnd.nextInt(2 * accents.size)
    for (k in d.radii.indices) {
        val j = k + off
        m[BAND + k] = if (j % 2 == 0) SALT else accents[(j / 2) % accents.size]
    }
    return m
}

// ---- the stones ----

private class Chip(val shape: List<Point>, val color: Int)
private fun stone(at: Point, s: Float, rnd: Random): List<Point> {
    val n = rnd.between(5, 8)
    val aspect = if (rnd.nextFloat() < 0.15f) rnd.between(1.6f, 2.4f) else rnd.between(1f, 1.4f)
    val turn = rnd.nextFloat() * TAUf
    val pts = ArrayList<Point>(n)
    for (i in 0 until n) {
        val a = (i + rnd.between(-0.35f, 0.35f)) * TAUf / n
        val r = s / 2f * rnd.between(0.65f, 1f)
        val px = r * cos(a) * aspect
        val py = r * sin(a) / aspect
        pts += Point(at.x + px * cos(turn) - py * sin(turn), at.y + px * sin(turn) + py * cos(turn))
    }
    return hull(pts)
}

private fun hull(p: List<Point>): List<Point> {
    val s = p.sortedWith(compareBy({ it.x }, { it.y }))
    fun cross(o: Point, a: Point, b: Point) = o.vecTo(a).cross(o.vecTo(b))
    val lower = ArrayList<Point>()
    for (q in s) {
        while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), q) <= 0f) lower.removeAt(lower.size - 1)
        lower += q
    }
    val upper = ArrayList<Point>()
    for (q in s.asReversed()) {
        while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), q) <= 0f) upper.removeAt(upper.size - 1)
        upper += q
    }
    return lower.dropLast(1) + upper.dropLast(1)
}

private fun grown(shape: List<Point>, margin: Float): List<Point> {
    val mid = Point(shape.map { it.x }.average().toFloat(), shape.map { it.y }.average().toFloat())
    var r = 0f
    for (p in shape) r += dist(mid, p)
    r /= shape.size
    val k = (r + margin) / max(r, 0.01f)
    return shape.map { lerp(mid, it, k) }
}

// big stones first, then smaller ones into the gaps, down to sand
private fun pack(fid: IntArray, mixes: Map<Int, Mix>, rnd: Random): List<Chip> {
    val used = BooleanArray(W * H)
    val chips = ArrayList<Chip>()
    var s = 110f
    while (s > 1.4f) {
        val sand = s < 4f
        val tries = ((W * H) / (s * s) * (if (sand) SAND else TRIES)).toInt()
        val gap = max(0.7f, 0.08f * s)
        repeat(tries) {
            val at = Point(rnd.nextFloat() * W, rnd.nextFloat() * H)
            val f = fid[at.y.toInt() * W + at.x.toInt()]
            val mix = mixes.getValue(f)
            val size = s * rnd.between(0.75f, 1.25f)
            if (size > mix.top && !sand) return@repeat
            val shape = stone(at, size, rnd)
            // stays in its own field, clear of the brass
            forEachPixelInConvexPolygon(grown(shape, STRIP / 2f + 0.5f), W, H) { if (fid[it] != f) return@repeat }
            val room = grown(shape, gap / 2f)
            forEachPixelInConvexPolygon(room, W, H) { if (used[it]) return@repeat }
            forEachPixelInConvexPolygon(room, W, H) { used[it] = true }
            val c = mix.chips.random(rnd)
            val shade = rnd.between(-0.06f, 0.06f)
            chips += Chip(shape, if (shade > 0f) lerpColor(c, BwColors.stoneWhite, shade) else lerpColor(c, BwColors.stoneBlack, -shade))
        }
        s *= 0.82f
    }
    return chips
}

// laying the floor

private fun brass(c: Canvas, p: Path, centre: Point) {
    c.drawPath(p, strokeOf(BRASS_EDGE, STRIP + 1.4f))
    val stops = IntArray(13) {
        val a = it * TAUf / 12f
        // polished brass is bright where the strip runs across the light, dull along it
        val b = 0.5f + 0.5f * cos(2f * (a + PIf / 2f) - 2f * 0.6f)
        lerpColor(0xFF9A7434.toInt(), 0xFFF1D58E.toInt(), b)
    }
    c.drawPath(p, strokeOf(BRASS, STRIP).apply { shader = Shader.makeSweepGradient(centre.x, centre.y, gradientOf(stops)) })
}

private fun strips(c: Canvas, d: Design) {
    c.save()
    c.clipPath(circle(d.hub, d.halo.last()), ClipMode.DIFFERENCE, true)
    for (r in d.radii.drop(1)) brass(c, circle(d.pivot, r), d.pivot)
    c.restore()
    for (r in d.halo) brass(c, circle(d.hub, r), d.hub)
    for (p in d.petals()) brass(c, p, d.hub)
    // a boss where the circles meet, else they melt into a blob
    c.drawCircle(d.hub, STRIP * 2.6f, fillOf(BRASS_EDGE))
    c.drawCircle(d.hub, STRIP * 2.3f, fillOf(BRASS).apply {
        shader = Shader.makeRadialGradient(d.hub.x - STRIP, d.hub.y - STRIP, STRIP * 3f, gradientOf(intArrayOf(0xFFF6E2A6.toInt(), BRASS, 0xFF8A672C.toInt())))
    })
}

// the polish: a window, soft and faint, as the floor gives it back
private fun window(c: Canvas, rnd: Random) {
    val x = W * rnd.between(0.05f, 0.55f)
    val y = H * rnd.between(0.05f, 0.5f)
    val pw = W * 0.16f
    val ph = H * 0.34f
    val skew = rnd.between(-0.35f, 0.35f)
    val paint = blurPaint(28f, BlendMode.SCREEN).apply {
        color = Color.WHITE
        alpha = 34 // it only has to whisper polish
    }
    for (k in 0..1) {
        val px = x + k * pw * 1.12f
        c.drawPath(closedPathOf(Point(px, y), Point(px + pw, y), Point(px + pw + skew * ph, y + ph), Point(px + skew * ph, y + ph)), paint)
    }
}

fun main(args: Array<String>) {
    val gart = Gart.of("glarea", W, H)
    val sw = Stopwatch()
    val design = Design(Random(SEED * 7919L + 1))
    val mixes = mixes(design, Random(SEED * 7919L + 2))
    val fid = IntArray(W * H) { design.field(Point(it % W + 0.5f, it / W + 0.5f)) }
    val chips = pack(fid, mixes, Random(SEED * 7919L + 3))

    val big = gart.supersampled(SS)
    Gartmap(big).use { m ->
        val bw = W * SS
        for (i in m.pixels.indices) {
            val f = design.field(Point((i % bw + 0.5f) / SS, (i / bw + 0.5f) / SS))
            m.pixels[i] = mixes.getValue(f).binder
        }
        m.drawToCanvas()
    }
    val c = big.canvas
    c.save()
    c.scale(SS.toFloat(), SS.toFloat())
    for (ch in chips) c.drawPath(closedPathOf(ch.shape), fillOf(ch.color))

    val panel = Rect.makeLTRB(WALL, WALL, W - WALL, H - WALL)
    c.save()
    if (WALL > 0f) c.clipRect(panel, ClipMode.INTERSECT, true)
    strips(c, design)
    c.restore()
    if (WALL > 0f) brass(c, PathBuilder().addRect(panel).detach(), Point(W / 2f, H / 2f))
    window(c, Random(SEED * 7919L + 4))
    c.restore()

    val g = big.downsample(SS)
    gart.saveImage(g, OUT.ensureExtension())
    println("glarea: seed=$SEED, ${chips.size} chips, ${sw.ms}ms")
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
