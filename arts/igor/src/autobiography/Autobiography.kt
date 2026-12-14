package autobiography

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.space.clamped
import dev.oblac.gart.color.space.mix
import dev.oblac.gart.color.space.plus
import dev.oblac.gart.color.space.times
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.TAU
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.GaussianFunction
import dev.oblac.gart.math.globalStdDev
import dev.oblac.gart.math.hash01
import dev.oblac.gart.math.lerp
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.noise.fbm
import dev.oblac.gart.noise.ringNoise
import dev.oblac.gart.util.Stopwatch
import dev.oblac.gart.util.parallelForRows
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.Point
import java.io.File
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * autobiography - gart draws its own lifetime as the cut face of a tree. its a bit of an agate too.
 *
 * one band is one year. the oldest year is next to the heart. january is at twelve oclock and
 * the year runs clockwise, so a month has the same place in every band.
 * a band is wide where a lot of code came in. it is dark and rough where there are many
 * commits a day. each commit is one short dark nick across its band, at the angle of its date.
 * the nick is orange when the commit deleted more than it added.
 * a gold flake is the first kotlin file of a new arts folder. the grain bends round it.
 * a band has one grain line for each week with a commit in it, so a full year has about 50.
 *
 * the commits are in history.tsv, and History.kt writes that file. the seed rolls only the small
 * things: the heart outline, a width wobble per year, and a lane for a commit alone on its day.
 *
 *   java @arts/igor/build/classpath.txt -Dheadless=1 autobiography.AutobiographyKt
 */
private val SEED = pi("seed", 1)
private val SIDE = pi("size", 1200, 64..16000)
private val SS = pi("ss", 3, 1..6)
private val OUT = ps("out", "autobiography")
private val DATA = ps("data", "arts/igor/res/autobiography")
private val LAYER = Layer.valueOf(ps("layer", "finished").uppercase())

private enum class Layer { SHAPE, WASH, GRAIN, FINISHED }

private const val N = 16384 // samples round a ring, a power of two so wrapping is a mask
private const val TURN = 365.25 // the smoothing counts days, every year the same

// the window on the slice, in drawing units. the slice is a touch off centre,
// and 1.105 stretches it tall on purpose
private const val VIEW = 1770f
private const val TALL = 1.105f
private val EYE = Point(17f, 12f)

// the place of a pixel on the slice, in drawing units from the heart. the pixel can be a fraction of one
private fun spotAt(pixel: Point, side: Int) =
    Point((pixel.x / side - .5f) * VIEW + EYE.x, (pixel.y / side - .5f) * VIEW / TALL + EYE.y)

// and back
private fun pixelAt(spot: Point, side: Int) =
    Point((.5f + (spot.x - EYE.x) / VIEW) * side, (.5f + (spot.y - EYE.y) * TALL / VIEW) * side)

// --- the pigments ------

// colours are 0..1, but the amounts added to them below are in 8 bit levels
private const val LEVEL = 1 / 255f

private val pal = Palette(
    0xFF061727, 0xFF093454, 0xFF107378, // cold: ink, indigo, teal
    0xFF6D2219, 0xFFD03C1E, 0xFFEB833F, // warm: rust, vermilion, saffron
    0xFF964A0B, 0xFFE7A232, 0xFFFFF1AD, // leaf gold: shadow, body, glint
    0xFFEFDCB0, 0xFFFEF1CC, // cream thread, the pale inside of a cut
    0xFF9D3015, 0xFFF68849, // a cut that deleted
)
private val INK = Color4f(pal[0])
private val INDIGO = Color4f(pal[1])
private val TEAL = Color4f(pal[2])
private val RUST = Color4f(pal[3])
private val VERMILION = Color4f(pal[4])
private val SAFFRON = Color4f(pal[5])
private val LEAF_DARK = Color4f(pal[6])
private val LEAF = Color4f(pal[7])
private val GLINT = Color4f(pal[8])
private val CREAM = Color4f(pal[9])
private val NICK = Color4f(pal[10])
private val SCAR = Color4f(pal[11])
private val SCAR_LIGHT = Color4f(pal[12])

private val PAPER = Color4f(BwColors.creamPaper) + .5f * LEVEL
private val GROUND = Color4f(BwColors.stonePaper) + .5f * LEVEL

private fun sat(x: Float) = x.coerceIn(0f, 1f)

// 1 on every whole phase, soft either side
private fun stripe(phase: Float, weight: Float, feather: Float): Float {
    val d = abs(phase - floor(phase + .5f))
    return smoothstep(weight + feather, weight - feather, d)
}

// the paper tooth

private fun hash(x: Int, y: Int) = 2 * hash01(x, y, 0) - 1 // -1..1

// simplex at half pitch. at 1 the grain lines scramble and the vermilion breaks into blots
private const val PITCH = .5f
private fun noise(x: Float, y: Float) = SimplexNoise.noise(x * PITCH, y * PITCH)

private fun grain(p: Point, scale: Float) = noise(p.x / scale + 231.3f, p.y / scale - 124.6f)

private fun turb(p: Point, scale: Float) =
    fbm(p.x / scale + 231.3f, p.y / scale - 124.6f, octaves = 4, lacunarity = 2.06f, gain = .6f, frequency = PITCH, amplitude = .62f)

// one closed line round the year, a value per bin
private class Ring {
    val bins = DoubleArray(N)
    operator fun get(i: Int) = bins[i]
    operator fun set(i: Int, v: Double) { bins[i] = v }

    // the value at a fractional bin, across the seam
    fun at(a: Float): Float {
        val i = a.toInt()
        return lerp(bins[i and (N - 1)].toFloat(), bins[(i + 1) and (N - 1)].toFloat(), a - i)
    }
}

// commits a day round one year, smoothed over 2, 6 and 15 days
private class Crowd {
    val sharp = Ring()
    val mid = Ring()
    val broad = Ring()
    fun at(a: Float) = Busy(sharp.at(a), mid.at(a), broad.at(a))
}

private class Busy(val sharp: Float, val mid: Float, val broad: Float)

private val HEART = Busy(.5f, .5f, 0f) // the heart has no commits, so its a fixed value

// growing the rings

private class Mark(val event: Event, name: String?, radius: Double) {
    private val angle = event.turn * TAU
    val gold = name != null
    val phi = angle.toFloat()
    val at = Point((radius * sin(angle)).toFloat(), (-radius * cos(angle)).toFloat())
    val size = (ln1p(event.adds.toDouble() + event.dels) / 7.0).toFloat()
    val deletion = (event.adds - event.dels) / (event.adds + event.dels + 1.0) < -.1
}

// a gaussian round the year
private fun bell(days: Double): DoubleArray {
    val g = GaussianFunction(1 / (days * sqrt(TAU)), 0, days)
    return DoubleArray(N) { i ->
        val x = i * TURN / N
        (g(x) + g(x - TURN) + g(x + TURN)).toDouble()
    }
}

// smooth noise round the year, with nothing much finer than `days` in it
private fun wobble(rnd: Random, days: Double): DoubleArray {
    val centre = Point(rnd.nextFloat() * 100, rnd.nextFloat() * 100)
    val raw = DoubleArray(N) { ringNoise(it * TAUf / N, (10 / days).toFloat(), centre).toDouble() }
    val mean = raw.average()
    val spread = globalStdDev(raw)
    return DoubleArray(N) { (raw[it] - mean) / spread }
}

private class Growth(events: List<Event>, seed: Int) {
    val ring = Array(YEARS + 1) { Ring() } // ring[0] is the edge of the heart
    val crowd = Array(YEARS) { Crowd() }
    val marks = ArrayList<Mark>()
    val weeks = List(YEARS) { y -> events.filter { it.year == y }.distinctBy { (it.day.dayOfYear - 1) / 7 }.size } // weeks with a commit

    init {
        grow(events, seededRandom(seed))
        place(events, Random(seed * 7919L + 1))
    }

    private fun grow(events: List<Event>, rnd: Random) {
        val broad = bell(23.0)
        val middle = bell(8.0)
        val narrow = bell(2.75)
        val impact = DoubleArray(N) { .68 * broad[it] + .24 * middle[it] + .08 * narrow[it] }
        val two = bell(2.0)
        val six = bell(6.0)
        val fifteen = bell(15.0)
        val heartSlow = wobble(rnd, 29.0)
        val heartQuick = wobble(rnd, 13.0)
        for (i in 0 until N) ring[0][i] = 42 + 3 * heartSlow[i] + 1.5 * heartQuick[i]
        for (y in 0 until YEARS) {
            // size widens the band, count only darkens it. asinh stops one huge commit from owning the outline
            val growth = DoubleArray(N)
            val slow = wobble(rnd, 27.0)
            val mid = wobble(rnd, 10.0)
            val quick = wobble(rnd, 3.5)
            for (e in events) if (e.year == y) {
                val bin = round(e.turn * N).toInt() and (N - 1)
                val weight = .52 + .38 * ln1p(e.adds.toDouble()) - .26 * ln1p(e.dels.toDouble())
                for (i in 0 until N) {
                    val j = (i - bin) and (N - 1)
                    growth[i] += weight * impact[j]
                    crowd[y].sharp[i] += two[j]
                    crowd[y].mid[i] += six[j]
                    crowd[y].broad[i] += fifteen[j]
                }
            }
            for (i in 0 until N) {
                val w = 60.0 + 118.0 * asinh(.8 * growth[i]) + 5.5 * slow[i] + 3 * mid[i] + quick[i]
                ring[y + 1][i] = ring[y][i] + max(42.0, w) // 42: a silent month still grows, and rings never cross
            }
        }
    }

    // the angle is the time
    private fun place(events: List<Event>, lanes: Random) {
        val perDay = events.groupingBy { it.day }.eachCount()
        val rank = HashMap<LocalDate, Int>()
        for (e in events) {
            val m = perDay.getValue(e.day)
            val i = rank.getOrDefault(e.day, 0)
            rank[e.day] = i + 1
            val lane = if (m == 1) .2 + .6 * lanes.nextDouble() else .15 + .7 * (i + .5) / m
            val j = (N * e.turn).toInt() and (N - 1) // floor here, the growth above rounds
            fun mark(name: String?, u: Double) {
                marks += Mark(e, name, ring[e.year][j] + u * (ring[e.year + 1][j] - ring[e.year][j]))
            }
            if (e.births.size < 2) mark(e.births.firstOrNull(), lane)
            else e.births.forEachIndexed { q, name -> mark(name, .16 + .68 * q / (e.births.size - 1)) }
        }
    }
}

// the gold marks on a coarse grid, in its 3x3 block, to find the ones near a spot
private class Knots(marks: List<Mark>) {
    private val cells = Array(40 * 40) { ArrayList<Mark>() }
    private fun cell(v: Float) = (20 + floor(v / 52).toInt()).coerceIn(0, 39)

    init {
        for (m in marks) if (m.gold) {
            val i = cell(m.at.x)
            val j = cell(m.at.y)
            for (p in max(0, i - 1)..min(39, i + 1)) for (q in max(0, j - 1)..min(39, j + 1)) cells[p * 40 + q].add(m)
        }
    }

    fun near(spot: Point): List<Mark> = cells[cell(spot.x) * 40 + cell(spot.y)]
}

// the slice

private class Slice(private val g: Growth) {
    private val ring = g.ring
    private val crowd = g.crowd
    private val lines = listOf(3) + g.weeks // grain lines across the heart and each year. the 3 is by eye, the heart has no data

    private val knots = Knots(g.marks)

    // the colour at one sample. rv is the dice of the sample, rv2 of its pixel
    private fun shade(spot: Point, rv: Float, rv2: Float, layer: Layer): Color4f {
        val dust = grain(spot, .65f)
        val fine = turb(spot, 3.7f)
        val bleed = turb(spot, 27f)
        val field = turb(spot.offset(100f, 0f), 106f)
        val tooth = (rv * 3.6f + rv2 * 2f + fine * 2.5f + bleed * 1.6f + field * 1.8f + dust * 2) * LEVEL
        val base = PAPER + tooth
        val ground = GROUND + tooth

        // pull the sample toward each knot before the polar lookup, then the grain wraps round it
        var p = spot
        if (layer == Layer.FINISHED || layer == Layer.GRAIN) {
            for (m in knots.near(spot)) {
                val dx = p.x - m.at.x
                val dy = p.y - m.at.y
                val range = (if (m.event.year == 0) 6f else 8.15f) * (1 + .4f * m.size)
                val d = hypot(dx, dy) / range
                if (d < 4) {
                    val pull = .79f * smoothstep(3.8f, .65f, d) / (1 + .213f * d * d)
                    p = Point(p.x - pull * dx, p.y - pull * dy)
                }
            }
        }
        val x = p.x
        val y = p.y
        val r = hypot(x, y)
        val a = (atan2(x, -y) / TAUf + 1) * N
        val rim = ring[YEARS].at(a)
        if (r > rim + 22) return ground

        // busy stretches get a ragged edge
        var rough = .31f
        for (i in 0 until YEARS) {
            val lo = ring[i].at(a)
            val hi = ring[i + 1].at(a)
            val weight = smoothstep(lo - 42, lo + 26, r) * smoothstep(hi + 26, hi - 42, r)
            rough += 1.04f * (1 - exp(-.844f * crowd[i].mid.at(a))) * weight
        }
        val rr = if (layer == Layer.SHAPE) r else r + rough * (.51f * fine + .15f * dust + 2.47f * bleed + 4.5f * field + .16f * rv)
        val edge = rr - rim
        if (edge > 4) return ground

        // k = 0 is the heart, 1..5 the years. u runs 0..1 across the band
        var k = 0
        while (k < YEARS && rr > ring[k].at(a)) k++
        val right = ring[k].at(a)
        val left = if (k > 0) ring[k - 1].at(a) else 0f
        val u = (rr - left) / (right - left)
        if (layer == Layer.SHAPE) {
            if (edge > 0) return ground
            if (k == 0) return VERMILION
            if (right - rr < 3.2f) return INK
            return base.mix(if (k % 2 == 0) TEAL else INDIGO, .06f + .09f * u)
        }

        val busy = if (k > 0) crowd[k - 1].at(a) else HEART
        val act = 1 - exp(-1.5f * busy.mid)
        val wide = 1 - exp(-1.33f * busy.broad)
        val fire = 1 - exp(-busy.sharp)
        val inner = sin(PIf * u) // 0 on both edges of the band, so nothing below moves a boundary
        val wave = (.56f + .6f * act) * (.089f * field + .014f * bleed + .08f * grain(p.offset(k * 38f, 0f), 180f))
        val v = u + inner * wave
        val l = k + v
        val big = grain(p.offset(21f, -5f), 227f)
        val medium = grain(p.offset(122f, 0f), 74f)
        val w = .16f * bleed + .12f * field + .15f * big + .081f * medium + .025f * rv + .09f * fine

        // the wash
        val deep = smoothstep(.21f, .96f, v + .24f * big + .075f * field)
        val cold = when (k) {
            0 -> VERMILION.mix(SAFFRON, sat(1 - v + w))
            2, 4 -> TEAL.mix(INDIGO, deep)
            else -> INDIGO.mix(INK, deep)
        }
        var wash = when (k) {
            0 -> .94f + w * .4f
            1 -> .54f + .36f * act + w
            2 -> .43f + .22f * deep + .36f * act + w
            3 -> .42f + .33f * deep + .31f * act + w
            4 -> .19f + .33f * deep + .35f * act + w
            else -> .17f + .46f * deep + .36f * act + w
        }
        if (k > 0) wash += .21f * (act - .6f) + .09f * (fire - .5f) - .105f
        val vol = .5f + .5f * noise(l * 8.32f + 7, field * .37f + 3.8f)
        val ph = v * lines[k] + inner * (.52f * noise(l * 5.7f, x / 186 + y / 243) + .36f * medium + .14f * bleed)
        val micro = noise(ph * 1.08f, field * .52f + 2)
        wash += .18f * (vol - .5f) + .073f * micro - .42f * smoothstep(.10f, -.01f, v + bleed * .036f) + .30f * smoothstep(.87f, 1f, v + bleed * .025f)
        ///
        val wet = smoothstep(.22f, .88f, wide + .38f * big + .19f * medium)
        val band = smoothstep(.29f, .01f, abs(v - .28f + .09f * big + .02f * bleed))
        val tint = when (k) {
            2 -> .5f * smoothstep(.07f, .32f, .48f * band - .15f + .13f * big)
            3 -> wet * smoothstep(.11f, .52f, .62f * band + .27f * big + .21f * medium)
            4 -> .72f * wet * smoothstep(.30f, .70f, .27f * band - .34f * big + .23f * medium)
            5 -> .97f * smoothstep(.35f, .96f, wet) * smoothstep(.23f, .61f, .56f * band + .29f * big + .11f * medium)
            else -> 0f
        }
        val pigment = cold.mix(SAFFRON.mix(VERMILION, sat(.66f + .64f * field)), tint)
        var color = base.mix(pigment, sat(wash + .22f * tint))

        if (layer != Layer.WASH) {
            // the grain: a dark line, a thin paper line beside it and a faint double
            val main = stripe(ph, .052f + .055f * micro + .08f * vol, .044f)
            val thin = stripe(ph + .23f, .029f, .032f)
            val second = stripe(ph * 2.005f - .3f, .036f, .063f)
            val flow = grain(p, 8.1f) + .27f * rv + .37f * fine
            val lineInk = INK.mix(RUST, sat(1.45f * tint + if (k == 0) 1f else 0f))
            val strength = sat(.69f - .21f * flow + .32f * micro)
            val haze = stripe(ph, .21f, .16f)
            color = color.mix(lineInk, sat(.18f * haze + .14f * second + strength * main))
            color = color.mix(base, sat(thin * (.58f + .49f * flow) + .1f * second))
            // the year line: ink at the outside, a cream break just inside the next one
            color = color.mix(lineInk, .84f * smoothstep(5.7f, 0f, right - rr + 1.5f * fine + .35f * rv))
            color = color.mix(base, .96f * smoothstep(5.8f, 1.6f, rr - left + .65f * fine + .38f * rv))
        }
        if (k == 0) color = color.mix(VERMILION.mix(SAFFRON, sat(.3f + w + .37f * bleed)), .77f)
        color += (7 * rv + 5 * rv2 + 8 * fine + 5 * bleed + 5 * dust) * LEVEL
        color = color.mix(base, .6f * smoothstep(.81f, 1.47f, .52f * rv + .89f * fine + .35f * dust + .40f * bleed))
        return color.mix(ground, smoothstep(-.25f, .4f, edge))
    }

    fun render(pixels: IntArray, side: Int, samples: Int, layer: Layer) {
        parallelForRows(side) { y0, y1 ->
            for (j in y0 until y1) for (i in 0 until side) {
                var acc = Color4f(0f, 0f, 0f)
                val rv2 = hash(i + 700, j + 870)
                for (sy in 0 until samples) for (sx in 0 until samples) {
                    val spot = spotAt(Point(i + (sx + .5f) / samples, j + (sy + .5f) / samples), side)
                    acc += shade(spot, hash(i * samples + sx, j * samples + sy), rv2, layer)
                }
                pixels[j * side + i] = (acc * (1f / (samples * samples))).clamped().toColor()
            }
        }
        if (layer != Layer.FINISHED) return
        // the cuts first, then all the gold on top
        g.marks.sortedBy { it.gold }.forEachIndexed { id, m -> stamp(pixels, side, m, id) }
    }
}

// one mark, straight onto the pixels
private fun stamp(pixels: IntArray, n: Int, m: Mark, id: Int) {
    val s = m.size
    var w = if (m.gold) 4.4f + 6.2f * s else 1.22f + 1.6f * s
    var h = if (m.gold) 3.75f + 2.55f * s else 2.05f + 4.56f * s
    if (m.gold && m.event.year == 0) { // the first band is narrow, full flakes crowd it
        w *= .72f
        h *= .69f
    }
    val centre = pixelAt(m.at, n)
    val xi = centre.x.toInt()
    val yi = centre.y.toInt()
    val b = ceil(max(w, h) * 2.6f * n / VIEW + 3).toInt()
    val tilt = if (m.gold) .45f * hash(id, 13) else .21f * hash(id, 93)
    val c = cos(m.phi + tilt)
    val t = sin(m.phi + tilt)
    val blur = VIEW / n / w * .51f
    for (j in max(0, yi - b)..min(n - 1, yi + b)) for (i in max(0, xi - b)..min(n - 1, xi + b)) {
        val at = spotAt(Point(i + .5f, j + .5f), n)
        val dx = at.x - m.at.x
        val dy = at.y - m.at.y
        val u = (dx * c + dy * t) / w
        val v = (dx * t - dy * c) / h
        val dist = hypot(u, v)
        if (dist > 2.1f) continue
        val rnd = hash(i, j)
        val wet = grain(at, 1.5f) + .2f * rnd
        val z = grain(at, 3.5f)
        val d = dist + .102f * wet + .135f * z //not a clean ellipse
        var p = Color4f(pixels[j * n + i])
        if (m.gold) {
            // a cream hairline, a dark socket, then the leaf with its own flecks
            p = p.mix(CREAM, .68f * stripe(d * .57f + .14f, .038f, blur * .54f))
            p = p.mix(INK, .84f * smoothstep(1.56f + blur, 1.05f - blur, d))
            val flecks = smoothstep(.63f, 1f, wet + .36f * z) * smoothstep(1.84f, 1.18f, d)
            val f = .58f + .16f * rnd + .28f * wet + .23f * z + .16f * u - .22f * v
            val leaf = if (f < .52f) LEAF_DARK.mix(LEAF, sat(1.92f * f)) else LEAF.mix(GLINT, sat(2.1f * (f - .52f)))
            p = p.mix(leaf, sat(smoothstep(1 + blur, 1 - blur, d) + flecks))
        } else {
            p = p.mix(if (m.deletion) SCAR else INK, .88f * smoothstep(1.14f + blur, .75f - blur, d))
            p = p.mix(if (m.deletion) SCAR_LIGHT else NICK, .84f * smoothstep(.62f + blur, .43f - blur, d + .16f * u))
        }
        pixels[j * n + i] = p.clamped().toColor()
    }
}

fun main(args: Array<String>) {
    val gart = Gart.of("autobiography", SIDE, SIDE)
    val sw = Stopwatch()
    val events = readHistory(File(DATA, "history.tsv"))
    val growth = Growth(events, SEED)

    val g = gart.gartvas()
    Gartmap(g).use { m ->
        Slice(growth).render(m.pixels, SIDE, SS, LAYER)
        m.drawToCanvas()
    }
    gart.saveImage(g, OUT.ensureExtension())
    val rim = growth.ring[YEARS]
    println("autobiography: seed=$SEED, ${events.size} commits, ${growth.marks.count { it.gold }} gold, rim ${"%.3f".format(rim.bins.min())}..${"%.3f".format(rim.bins.max())}, ${sw.ms}ms")
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
