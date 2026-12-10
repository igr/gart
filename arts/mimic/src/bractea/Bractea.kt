package bractea

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.darken
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.fx.addGrain
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.between
import dev.oblac.gart.gfx.angleTo
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.math.dist
import dev.oblac.gart.math.distSquared
import dev.oblac.gart.math.hash01
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.noise.noiseOffset
import dev.oblac.gart.pixels.boxBlur
import dev.oblac.gart.pixels.boxDownsample
import dev.oblac.gart.util.Stopwatch
import dev.oblac.gart.util.parallelForRows
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * bractea - a gold ground with no picture on it. only the tooling is left.
 */
fun main(args: Array<String>) {
    val sw = Stopwatch()
    val gart = Gart.of("bractea", W, H)
    val rng = seededRandom(SEED)
    val design = Design(rng)
    val strikes = design.strikes(rng)
    val relief = Relief(design, strikes)
    val big = light(relief)
    val g = gart.gartvas()
    Gartmap(g).use { m ->
        boxDownsample(big, SS, m)
        m.drawToCanvas()
    }
    addGrain(g, 0.02f, SEED)
    gart.saveImage(g, OUT.ensureExtension())
    println("bractea: seed=$SEED, arcs=${design.arcs.joinToString { it.finish.name.lowercase() }}, ${strikes.size} strikes, ${sw.ms}ms")
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}

private const val W = 1400
private const val H = 1400

private val SEED = pi("seed", 1)
private val OUT = ps("out", "bractea")
private val SS = pi("ss", 3, 1..4)
private val ARCS = pi("arcs", 6, 1..14)       // compass circles. 1 is a lone halo
private val WEAR = pf("wear", 0.45f, 0f..1f)  // how much leaf the hands took. 0 is a new panel
private val CRACK = pf("crack", 1f, 0f..2f)   // the craquelure. 0 is none

// big px in a unit. a unit is a thousandth of the width
private val U = W / 1000f * SS
private val WB = W * SS
private val HB = H * SS
private val NZ = noiseOffset(SEED.toLong())

// the tooling, in units ----
private const val FRAME_IN = 30f     // the border band runs this far in from the edge
private const val FRAME_BAND = 8f    // half its width
private const val LINE_AT = 0.84f    // incised lines sit at this share of the half width of a band
private const val BEAD_AT = 0.62f
private const val TOOL_AT = 0.45f    // reach of the main punch, as a share of the half width
private const val LINE_W = 0.9f      // half width of a cut
private const val LINE_DEEP = 0.5f
private const val RAY_GAP = 7f
private const val DIAPER_GAP = 15f
private const val GRAIN_GAP = 2.5f
private const val BEAD_GAP = 2.3f

private val GRAIN_DOT = Dot(1.1f, 0.42f)
private val BEAD = Dot(0.85f, 0.4f)
private val NODE = Rosette(4, 2.8f, 0.5f)

// the leaf and the years
private const val LEAF_SIDE = 115f
private const val SEAM = 3f
private const val CRACK_X = 15f
private const val CRACK_Y = 38f
private const val CRACK_W = 0.55f
private const val CRACK_DEEP = 1.2f
private const val CUP = 0.25f
private const val CUP_REACH = 3f
private const val DIRT_R = 2.5f
private const val DIRT_K = 2.5f
private const val DIRT_MAX = 0.55f

// the stuff
private val GOLD = Palette(0xFF886B37, 0xFFE1C573, 0xFFF5E390)  // turned away, lit, the glint
private val BOLE = 0xFF9C4A2F.toInt()
private val GESSO = BwColors.parchment
private val DIRT = BwColors.warmBlack1

// the glow ----
// no room and no mirror. gold is bright where it leans toward the glow and dark where it doesnt
private val GLOW = Vec2(-0.05f, -0.12f)  // the lean that shines most, up left a bit
private const val EYE_BACK = 2.5f        // i stand this many widths back
private const val SHADE = 0.26f          // the bare clay and gesso dont shine, they just sit in the shade
private const val SWAY = 0.025f     // the board is not flat
private const val SWAY_L = 260f
private const val ISLAND_TILT = 0.03f

// the design ////

private enum class Finish { FLAT, GRAIN, RAYS, DIAPER }

// a punch face. off is from the middle of the face, depth in units, 0 off the face
private abstract class Tool(val reach: Float, val deep: Float) {
    abstract fun depth(off: Vec2): Float
}

// a paraboloid cup. t is the squared distance over the squared radius
private fun cup(t: Float) = if (t < 1f) 1f - t else 0f

private class Dot(r: Float, deep: Float) : Tool(r, deep) {
    override fun depth(off: Vec2) = deep * cup(off.dot(off) / (reach * reach))
}

private class Ring(val r: Float, val w: Float, deep: Float, val eye: Boolean) : Tool(r + w, deep) {
    override fun depth(off: Vec2): Float {
        val d = hypot(off.x, off.y)
        val t = (d - r) / w
        val dot = if (eye) cup(d * d / (w * w * 1.4f)) else 0f
        return deep * max(cup(t * t), dot)
    }
}

// petals round a small dot
private class Rosette(val petals: Int, r: Float, deep: Float) : Tool(r, deep) {
    private val step = (2 * PI / petals).toFloat()
    override fun depth(off: Vec2): Float {
        val heart = cup(off.dot(off) / (reach * reach * 0.07f))
        val petal = Vec2.of((atan2(off.y, off.x) / step).roundToInt() * step)
        val along = (off.dot(petal) - reach * 0.62f) / (reach * 0.38f)
        val across = off.dot(petal.perpendicular()) / (reach * 0.2f)
        return deep * max(heart, cup(along * along + across * across))
    }
}

// the point of a circle at angle t
private fun rim(c: Point, r: Float, t: Float) = c.offset(Vec2.of(t) * r)

// one blow of the hammer. at is in big px
private class Strike(val at: Point, val tool: Tool, val turn: Float, val force: Float)

// a compass circle. it was scratched in first, then tooled along. sizes in big px
private class Arc(val c: Point, val r: Float, val band: Float, val tool: Tool, val beads: Boolean, val finish: Finish, val turn: Float) {
    // long and short rays take turns, RAY_GAP apart at 0.7 of the radius
    val rays = max(24, (2 * PI * 0.7f * r / (RAY_GAP * U) / 2).roundToInt() * 2)
}

private class Design(rng: Random) {
    val arcs = compass(rng)
    private val frame = FRAME_IN * U
    private val frameBand = FRAME_BAND * U
    private val frameTool = Rosette(rng.between(5, 8), FRAME_BAND * TOOL_AT, 0.6f)

    private fun margin(p: Point) = minOf(p.x, p.y, WB - p.x, HB - p.y)

    // inside the border, where the design goes
    fun inside(p: Point, pad: Float = 0f) = margin(p) > frame + frameBand + pad

    private fun onFrame(p: Point, pad: Float = 0f) = abs(margin(p) - frame) < frameBand + pad

    // the first band at p, older arcs on top. -1 off the bands
    fun bandOf(p: Point, pad: Float = 0f): Int {
        for (i in arcs.indices) {
            val a = arcs[i]
            if (abs(dist(p, a.c) - a.r) < a.band + pad) return i
        }
        return -1
    }

    // the smallest circle round p. -1 on the open ground
    fun cellOf(p: Point): Int {
        var best = -1
        for (i in arcs.indices) {
            val a = arcs[i]
            if (dist(p, a.c) < a.r && (best < 0 || a.r < arcs[best].r)) best = i
        }
        return best
    }

    private fun finishAt(p: Point, pad: Float): Finish? {
        if (!inside(p, pad) || bandOf(p, pad) >= 0) return null
        val k = cellOf(p)
        return if (k < 0) Finish.FLAT else arcs[k].finish
    }

    // how deep the stylus went at p, in big px
    fun incision(p: Point): Float {
        if (onFrame(p)) return cut(abs(abs(margin(p) - frame) - frameBand * LINE_AT))
        if (!inside(p)) return 0f
        val b = bandOf(p)
        if (b >= 0) {
            val a = arcs[b]
            return cut(abs(abs(dist(p, a.c) - a.r) - a.band * LINE_AT))
        }
        val k = cellOf(p)
        if (k < 0) return 0f
        val a = arcs[k]
        return when (a.finish) {
            Finish.RAYS -> rays(p, a)
            Finish.DIAPER -> lattice(p, a)
            else -> 0f
        }
    }

    private fun rays(p: Point, a: Arc): Float {
        val d = dist(p, a.c)
        val step = (2 * PI / a.rays).toFloat()
        val t = a.c.angleTo(p).value
        val k = (t / step).roundToInt()
        // the short ones start further out, or the middle turns to mush
        val start = if (Math.floorMod(k, 2) == 0) 0.16f else 0.42f
        if (d < start * a.r) return 0f
        return cut(abs(sin(t - k * step)) * d, 0.8f)
    }

    private fun lattice(p: Point, a: Arc): Float {
        val s = DIAPER_GAP * U
        val warp = Vec2.of(a.turn)
        val off = a.c.vecTo(p)
        val u = off.dot(warp) / s
        val v = off.dot(warp.perpendicular()) / s
        val du = abs(u - u.roundToInt()) * s
        val dv = abs(v - v.roundToInt()) * s
        return cut(min(du, dv), 0.7f) * 0.8f
    }

    fun strikes(rng: Random): List<Strike> {
        val out = mutableListOf<Strike>()
        frameRow(rng, out)
        for (i in arcs.indices) bandRow(rng, i, out)
        for (i in arcs.indices) if (arcs[i].finish == Finish.DIAPER) nodes(rng, i, out)
        grain(rng, out)
        return out
    }

    private fun frameRow(rng: Random, out: MutableList<Strike>) {
        val f = frame
        val corners = listOf(Point(f, f), Point(WB - f, f), Point(WB - f, HB - f), Point(f, HB - f))
        fun row(off: Float, tool: Tool, gap: Float) {
            for (side in 0 until 4) {
                val a = corners[side]
                val b = corners[(side + 1) % 4]
                val side = a.vecTo(b)
                // pushed in or out of the frame line, square to the side
                val square = side.perpendicular() / dist(a, b)
                val n = (dist(a, b) / gap).roundToInt()
                for (k in 0 until n) {
                    val at = a.offset(side * (k / n.toFloat())).offset(square * off)
                    out += Strike(at, tool, rng.between(-0.08f, 0.08f), rng.between(0.88f, 1.12f))
                }
            }
        }
        row(0f, frameTool, frameTool.reach * U * 2.3f)
        row(frameBand * BEAD_AT, BEAD, BEAD_GAP * U)
        row(-frameBand * BEAD_AT, BEAD, BEAD_GAP * U)
    }

    private fun bandRow(rng: Random, i: Int, out: MutableList<Strike>) {
        val a = arcs[i]
        fun row(rr: Float, tool: Tool, gap: Float, turning: Boolean) {
            val reach = tool.reach * U
            val n = max(12, (2 * PI * rr / gap).roundToInt())
            val phase = rng.nextFloat() * 2 * PI.toFloat() / n
            for (k in 0 until n) {
                val t = phase + k * 2 * PI.toFloat() / n
                val at = rim(a.c, rr, t)
                // an older band is on top here
                if (!inside(at, reach) || bandOf(at, reach) != i) continue
                out += Strike(at, tool, if (turning) t + rng.between(-0.05f, 0.05f) else 0f, rng.between(0.88f, 1.12f))
            }
        }
        row(a.r, a.tool, a.tool.reach * U * 2.3f, true)
        if (a.beads) {
            row(a.r + a.band * BEAD_AT, BEAD, BEAD_GAP * U, false)
            row(a.r - a.band * BEAD_AT, BEAD, BEAD_GAP * U, false)
        }
    }

    // a punch on each node of the lattice
    private fun nodes(rng: Random, i: Int, out: MutableList<Strike>) {
        val a = arcs[i]
        val s = DIAPER_GAP * U
        val n = ceil(a.r / s).toInt() + 1
        val warp = Vec2.of(a.turn)
        val weft = warp.perpendicular()
        val pad = NODE.reach * U
        for (v in -n..n) for (u in -n..n) {
            val at = a.c.offset((warp * u + weft * v) * s)
            if (cellOf(at) != i || !inside(at, pad) || bandOf(at, pad) >= 0) continue
            out += Strike(at, NODE, a.turn, rng.between(0.9f, 1.1f))
        }
    }

    // granulation, a point struck over and over
    private fun grain(rng: Random, out: MutableList<Strike>) {
        val g = GRAIN_GAP * U
        val pad = GRAIN_DOT.reach * U + 0.5f * U
        var y = 0f
        var j = 0
        while (y < HB) {
            var x = if (j % 2 == 1) g / 2 else 0f
            while (x < WB) {
                val at = Point(x + rng.between(-0.2f, 0.2f) * g, y + rng.between(-0.2f, 0.2f) * g)
                val force = rng.between(0.8f, 1.15f)
                if (rng.nextFloat() > 0.03f && finishAt(at, pad) == Finish.GRAIN) out += Strike(at, GRAIN_DOT, 0f, force)
                x += g
            }
            y += g * 0.866f
            j++
        }
    }
}

// a v cut by the stylus. d is the distance from the cut, big px
private fun cut(d: Float, half: Float = LINE_W): Float {
    val hw = half * U
    return if (d < hw) LINE_DEEP * U * (1f - d / hw) else 0f
}

// the gilder kept the opening of the compass, or took the golden one, or half
private val RATIOS = floatArrayOf(0.5f, 0.618f, 0.75f, 1f, 1f, 1.333f, 1.618f)

private fun compass(rng: Random): List<Arc> {
    val out = mutableListOf(arcOf(rng, Point(rng.between(0.36f, 0.64f) * WB, rng.between(0.36f, 0.64f) * HB), rng.between(0.24f, 0.36f) * WB))
    var tries = 0
    while (out.size < ARCS && tries++ < 500) {
        val parent = out[rng.nextInt(out.size)]
        val c: Point
        val r: Float
        if (rng.nextFloat() < 0.25f) {
            c = parent.c
            r = parent.r * if (rng.nextBoolean()) rng.between(0.55f, 0.78f) else rng.between(1.25f, 1.5f)
        } else {
            val t = rng.between(0f, 2 * PI.toFloat())
            c = rim(parent.c, parent.r, t)
            r = parent.r * RATIOS[rng.nextInt(RATIOS.size)]
        }
        if (fits(c, r, out)) out += arcOf(rng, c, r)
    }
    return out
}

private fun fits(c: Point, r: Float, arcs: List<Arc>): Boolean {
    if (r < 0.07f * WB || r > 0.8f * WB) return false
    val inner = (FRAME_IN + FRAME_BAND) * U
    var seen = 0
    for (k in 0 until 64) {
        val p = rim(c, r, k * 2 * PI.toFloat() / 64)
        if (p.x > inner && p.x < WB - inner && p.y > inner && p.y < HB - inner) seen++
    }
    if (seen < 10) return false
    // two bands on top of each other read as one fat smudge
    return arcs.none { dist(it.c, c) < 0.04f * WB && abs(it.r - r) < 0.05f * WB }
}

private fun arcOf(rng: Random, c: Point, r: Float): Arc {
    val half = (r / WB * 28f).coerceIn(6f, 10f)
    val reach = half * TOOL_AT
    val tool = when (rng.nextInt(4)) {
        0 -> Ring(reach * 0.7f, reach * 0.3f, 0.45f, false)
        1 -> Ring(reach * 0.7f, reach * 0.3f, 0.45f, true)
        2 -> Rosette(rng.between(5, 8), reach, 0.6f)
        else -> Dot(reach * 0.8f, 0.5f)
    }
    val t = rng.nextFloat()
    val finish = when {
        t < 0.38f -> Finish.GRAIN
        t < 0.6f -> Finish.FLAT
        t < 0.85f -> if (r > 0.12f * WB) Finish.RAYS else Finish.GRAIN
        else -> Finish.DIAPER
    }
    return Arc(c, r, half * U, tool, rng.nextFloat() < 0.6f, finish, (PI / 4).toFloat() + rng.between(-0.2f, 0.2f))
}

// the years

// the island at p and how far p is from its crack, big px. negative is in the crack
private class Crack(val island: Int, val edge: Float)

// the gesso shrank and split. the long cracks run with the grain of the board, up and down
private class Craquelure {
    private val sx = CRACK_X * U
    private val sy = CRACK_Y * U
    private val wobble = 34f * U

    fun at(p: Point): Crack {
        val q = Point(
            p.x + 5f * U * SimplexNoise.noise(p.x / wobble + NZ, p.y / wobble),
            p.y + 5f * U * SimplexNoise.noise(p.x / wobble, p.y / wobble + NZ + 31f)
        )
        val ci = floor(q.x / sx).toInt()
        val cj = floor(q.y / sy).toInt()
        var d1 = Float.MAX_VALUE
        var d2 = Float.MAX_VALUE
        var id1 = 0
        var id2 = 0
        var a = Point(0f, 0f)
        var b = Point(0f, 0f)
        for (j in cj - 1..cj + 1) for (i in ci - 2..ci + 2) {
            val site = Point((i + 0.15f + 0.7f * hash01(i, j, SEED)) * sx, (j + 0.15f + 0.7f * hash01(i, j, SEED + 1)) * sy)
            val d = distSquared(q, site)
            val id = i * 4096 + j
            if (d < d1) {
                d2 = d1
                id2 = id1
                b = a
                d1 = d
                id1 = id
                a = site
            } else if (d < d2) {
                d2 = d
                id2 = id
                b = site
            }
        }
        val edge = (d2 - d1) / (2f * dist(a, b))
        // each crack has its own width. many are hairlines, a few gape
        val h = hash01(min(id1, id2), max(id1, id2), SEED + 7)
        val width = CRACK * CRACK_W * U * (0.15f + 1.6f * h * h) * (0.7f + 0.6f * SimplexNoise.noise(p.x / (8f * U), p.y / (8f * U) + NZ))
        return Crack(id1, edge - width)
    }
}

// the relief of the panel in big px. 0 is the burnished leaf, down is negative
private class Relief(design: Design, strikes: List<Strike>) {
    val w = WB
    val h = HB
    val height = FloatArray(w * h)
    val edge = FloatArray(w * h)
    val island = IntArray(w * h)
    val dirt: FloatArray

    init {
        val cracks = Craquelure()
        parallelForRows(h) { y0, y1 ->
            for (y in y0 until y1) for (x in 0 until w) {
                val p = Point(x + 0.5f, y + 0.5f)
                val i = y * w + x
                height[i] = -design.incision(p)
                val c = cracks.at(p)
                edge[i] = c.edge
                island[i] = c.island
            }
        }
        // min is the same in any order, so each band of rows can walk the whole list
        parallelForRows(h) { y0, y1 -> for (s in strikes) stamp(s, y0, y1) }
        parallelForRows(h) { y0, y1 ->
            for (i in y0 * w until y1 * w) {
                val e = edge[i]
                height[i] = if (e < 0f) min(height[i], -CRACK_DEEP * U) else height[i] + CUP * CRACK * U * exp(-e / (CUP_REACH * U))
            }
        }
        // dirt sits where the surface is lower than round it
        val around = boxBlur(height, w, h, (DIRT_R * U).roundToInt().coerceAtLeast(1), 2)
        dirt = FloatArray(w * h) { 1f - exp(-max(0f, around[it] - height[it]) / U * DIRT_K) }
    }

    private fun stamp(s: Strike, y0: Int, y1: Int) {
        val reach = s.tool.reach * U
        val top = max(y0, floor(s.at.y - reach).toInt())
        val bottom = min(y1 - 1, ceil(s.at.y + reach).toInt())
        if (top > bottom) return
        val left = max(0, floor(s.at.x - reach).toInt())
        val right = min(w - 1, ceil(s.at.x + reach).toInt())
        val face = Vec2.of(s.turn)
        val across = face.perpendicular()
        for (y in top..bottom) for (x in left..right) {
            val off = s.at.vecTo(Point(x + 0.5f, y + 0.5f)) / U
            val d = s.tool.depth(Vec2(off.dot(face), off.dot(across)))
            if (d > 0f) {
                val i = y * w + x
                height[i] = min(height[i], -d * s.force * U)
            }
        }
    }
}

// the light

// 0..1, how much of the glow a spot with this tilt throws back at me
private fun shine(p: Point, tilt: Vec2): Float {
    // a far corner of the board sees the glow from another side, the same as a lean does
    val seen = Vec2(p.x - WB / 2f, p.y - HB / 2f) / (EYE_BACK * WB)
    val off = tilt * 2f + seen - GLOW
    return 1f - smoothstep(-0.2f, 0.4f, hypot(off.x, off.y))
}

// how far the hands got, about -1..1. the bottom got more of them
private fun rubbed(p: Point): Float {
    val a = SimplexNoise.noise(p.x / (300f * U) + NZ, p.y / (300f * U))
    val b = SimplexNoise.noise(p.x / (60f * U), p.y / (60f * U) + NZ)
    val c = SimplexNoise.noise(p.x / (9f * U) + NZ, p.y / (9f * U) + 13f)
    return 0.55f * a + 0.3f * b + 0.15f * c + 0.35f * (p.y / HB - 0.5f)
}

private fun light(rf: Relief): IntArray {
    val w = rf.w
    val h = rf.h
    val out = IntArray(w * h)
    val hg = rf.height
    val rub0 = 0.85f - 1.3f * WEAR
    val leaf = LEAF_SIDE * U
    parallelForRows(h) { y0, y1 ->
        for (y in y0 until y1) for (x in 0 until w) {
            val i = y * w + x
            val p = Point(x + 0.5f, y + 0.5f)
            val xl = max(x - 1, 0)
            val xr = min(x + 1, w - 1)
            val yu = max(y - 1, 0)
            val yd = min(y + 1, h - 1)
            val slope = Vec2((hg[y * w + xr] - hg[y * w + xl]) / (xr - xl), (hg[yd * w + x] - hg[yu * w + x]) / (yd - yu))

            // the leaf went down in squares, row by row, each over the edge of the last
            val row = floor(p.y / leaf).toInt()
            val col = floor((p.x + hash01(row, 0, SEED + 11) * leaf) / leaf).toInt()
            val lx = p.x + hash01(row, 0, SEED + 11) * leaf - col * leaf
            val ly = p.y - row * leaf
            val double = lx < SEAM * U || ly < SEAM * U

            val isl = rf.island[i]
            val lean = Vec2(
                SWAY * SimplexNoise.noise(p.x / (SWAY_L * U) + NZ, p.y / (SWAY_L * U)) +
                    ISLAND_TILT * (hash01(isl, 1, SEED) - 0.5f) + 0.012f * (hash01(row, col, SEED + 3) - 0.5f),
                SWAY * SimplexNoise.noise(p.x / (SWAY_L * U), p.y / (SWAY_L * U) + NZ + 50f) +
                    ISLAND_TILT * (hash01(isl, 2, SEED) - 0.5f) + 0.012f * (hash01(row, col, SEED + 4) - 0.5f)
            )
            val glint = shine(p, lean - slope)
            val gold = GOLD.sample(if (double) glint * 0.9f else glint)
            val e = rf.edge[i]
            out[i] = if (e < 0f) {
                DIRT
            } else {
                val rise = 0.25f * exp(-e / (CUP_REACH * U)) * CRACK
                val rub = rubbed(p) + rise
                val cover = 1f - smoothstep(rub0, rub0 + 0.14f, rub)
                val clay = 1f - smoothstep(rub0 + 0.34f, rub0 + 0.42f, rub)
                val under = darken(lerpColor(GESSO, BOLE, clay), SHADE)
                lerpColor(lerpColor(under, gold, cover), DIRT, DIRT_MAX * rf.dirt[i])
            }
        }
    }
    return out
}
