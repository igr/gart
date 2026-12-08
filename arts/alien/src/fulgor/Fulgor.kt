package fulgor

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.angle.sinf
import dev.oblac.gart.color.ToneCurve
import dev.oblac.gart.color.argb
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.gfx.Line
import dev.oblac.gart.gfx.angleTo
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.intersectionOf
import dev.oblac.gart.gfx.points
import dev.oblac.gart.gfx.segmentsCross
import dev.oblac.gart.gfx.toPath
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.hash01
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.noise.noiseOffset
import dev.oblac.gart.pixels.StrokeField
import dev.oblac.gart.pixels.boxBlur
import dev.oblac.gart.util.Stopwatch
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.Path
import org.jetbrains.skia.Point
import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/*
 * fulgor - a script that says nothing, bent in neon.
 *
 * the script has loops and arches, as in fast handwriting. each letter is one turn of a pen
 * that rolls forward. a wide turn makes a loop and a narrow turn makes an arch. a loop goes up
 * or down. the letters join into words, and the words make a few lines.
 *
 * each word is a glass tube of its own. nothing runs between the words.
 *
 * a loop crosses itself, and the later part of the tube lies on top. black paint hides the part
 * below on each side of the crossing. thus a loop has a front and a back.
 *
 * one word is nearly out. it keeps an ember at its start. the rest of it is unlit glass in the
 * light of the other words.
 *
 * the glow is light, added up. it has three parts: the gas in the tube, a halo round the tube,
 * and the light on the wall. one exposure takes all of it to the screen. thus the core burns
 * white and the halo keeps the colour of the gas.
 */

private const val W = 1414
private const val H = 2000
private val SEED = pi("seed", 7)
private val OUT = ps("out", "fulgor")

// the script
private val LINES = pi("lines", 5, 1..8)
private val XH = pf("xh", 70f, 30f..140f) // x-height
private val SLANT = pf("slant", 0.3f, 0f..0.8f) // forward lean, run over rise
private val LOOPS = pf("loops", 0.65f, 0f..1f) // share of the letters that looop

// the tube
private val TUBE = pf("tube", 11f, 5f..24f)
private val GLOW = pf("glow", 1f, 0f..3f)
private val GAP = pf("gap", 5f, 0f..20f)
private val DEAD = pi("dead", 2, 0..3) // words that are nearly out

private const val CORE = 5.5f // the gas. at 7 a green tube burned to plain white
private val TONE = ToneCurve(1.1f, 1f / 2.2f) // 1/2.2 is the way out of linear light
private const val HALO = 0.3f
private const val BLOOM = 0.12f
private const val NEAR = 0.35f // light on the wall right behind the tube
private const val FAR = 0.3f // 0.9 washed the whole wall in the gas colour, a fog
private const val GRAIN = 0.012f
private const val MILK = 1.6f // unlit coated glass throws back more than the plaster does

private val NZ = noiseOffset(SEED.toLong())

// the gases and the coated glass, in linear rgb, about as they photograph
private val GASES = listOf(
    Color4f(1f, 0.2f, 0.05f), // neon red
    Color4f(1f, 0.1f, 0.42f), // pink
    Color4f(0.1f, 0.38f, 1f), // argon blue
    Color4f(0.05f, 0.8f, 0.95f), // turquoise
    Color4f(0.25f, 1f, 0.3f), // green
    Color4f(1f, 0.62f, 0.08f), // gold
    Color4f(0.6f, 0.18f, 1f), // violet
)

private val PAIRS = listOf(1 to 3, 0 to 2, 5 to 6, 4 to 1, 2 to 5, 0 to 3)

// the script

private class Word(val path: Path, val gas: Int, val dead: Boolean = false)

private class Pen(var x: Float)

private fun script(rnd: Random): List<Word> {
    val pair = PAIRS[rnd.nextInt(PAIRS.size)]
    val pitch = 0.72f * H / LINES
    val pen = Pen(0f)
    val words = ArrayList<Word>()
    for (line in 0 until LINES) {
        val base = H / 2f + (line - (LINES - 1) / 2f) * pitch + 0.3f * XH
        pen.x = 0.12f * W + rnd.between(0f, 0.06f) * W
        var inLine = 0
        // words until the line is full. a first word always goes in
        while (true) {
            val letters = rnd.between(3, 7)
            if (inLine > 0 && pen.x + letters * 0.75f * XH + 1.5f * XH > 0.88f * W) break
            if (inLine > 0) pen.x += XH * rnd.between(0.7f, 1.1f) // the pen lifts
            val gas = if (rnd.nextBoolean()) pair.first else pair.second
            words += Word(word(pen, base, letters, rnd).toPath(), gas)
            inLine++
        }
    }

    val shift = W / 2f - (words.minOf { it.path.bounds.left } + words.maxOf { it.path.bounds.right }) / 2f
    // the dead ones come off
    val dead = words.indices.shuffled(Random(SEED * 7919 + 1)).take(DEAD)
    return words.mapIndexed { k, w -> Word(w.path.points().map { it.offset(shift, 0f) }.toPath(), w.gas, k in dead) }
}

private fun word(pen: Pen, base: Float, letters: Int, rnd: Random): List<Point> {
    val line = ArrayList<Point>()
    line += Point(pen.x, base)
    repeat(letters) { letter(pen, line, base, rnd) }
    // a small rising tail where the pen leaves the word
    for (k in 1..10) {
        val s = k / 10f
        val up = 0.55f * XH * s * s
        line += Point(pen.x + 0.45f * XH * s + SLANT * up, base - up)
    }
    pen.x = line.last().x
    return line
}

private fun letter(pen: Pen, line: MutableList<Point>, base: Float, rnd: Random) {
    val adv = XH * rnd.between(0.55f, 0.85f)
    val loop = rnd.nextFloat() < LOOPS
    val k = rnd.nextFloat()
    val h = when {
        !loop -> XH * rnd.between(0.8f, 1.05f)
        k < 0.5f -> XH * rnd.between(0.85f, 1.1f)
        k < 0.8f -> XH * rnd.between(2f, 2.5f)
        else -> -XH * rnd.between(1.4f, 1.8f)
    }
    val w = adv / TAUf * if (loop) rnd.between(1.6f, 2.4f) else rnd.between(0.1f, 0.6f)
    val x0 = pen.x
    for (i in 1..48) {
        val t = TAUf * i / 48
        val up = h * (1f - cos(t)) / 2f
        line += Point(x0 + adv * t / TAUf + w * sin(t) + SLANT * up, base - up)
    }
    pen.x = x0 + adv
}

// the crossing!

private class Under(val at: Float, val half: Float)

private fun crossings(words: List<Word>): List<List<Under>> {
    val under = words.map { ArrayList<Under>() }
    if (GAP == 0f) return under
    val lines = words.map { it.path.points() }
    for (a in lines.indices) {
        val low = lines[a]
        var along = 0f
        for (i in 0 until low.size - 1) {
            for (b in a until lines.size) {
                val top = lines[b]
                for (j in (if (b == a) i + 2 else 0) until top.size - 1) {
                    if (!segmentsCross(low[i], low[i + 1], top[j], top[j + 1])) continue
                    val x = intersectionOf(Line(low[i], low[i + 1]), Line(top[j], top[j + 1])) ?: continue

                    // a slanted crossing hides more of the tube below. 0.35 so a near miss is not a black word
                    val sin = abs(sinf(low[i].angleTo(low[i + 1]) - top[j].angleTo(top[j + 1])))
                    under[a] += Under(along + low[i].distanceTo(x), TUBE / 2f / max(sin, 0.35f) + GAP)
                }
            }
            along += low[i].distanceTo(low[i + 1])
        }
    }
    return under
}

private fun open(under: List<Under>, along: Float): Float {
    var k = 1f
    for (u in under) k = min(k, smoothstep(u.half - 2f, u.half, abs(along - u.at)))
    return k
}

// what is left of a dead tube
private fun ember(along: Float) = 0.015f + 0.45f * exp(-along / (0.6f * XH))

// the light

private fun light(words: List<Word>, tube: StrokeField, gases: List<Color4f>): Array<FloatArray> {

    val gas = Array(3) { FloatArray(W * H) }
    val under = crossings(words)
    for (p in 0 until W * H) {
        val i = tube.stroke[p]
        if (i < 0) continue
        val u = tube.across[p]
        val prof = (1f - 0.35f * u * u - 0.45f * u.pow(8)) * tube.cover[p]
        val ink = gases[words[i].gas]
        var lit = open(under[i], tube.along[p])
        if (words[i].dead) lit *= ember(tube.along[p])
        gas[0][p] = ink.r * CORE * prof * lit
        gas[1][p] = ink.g * CORE * prof * lit
        gas[2][p] = ink.b * CORE * prof * lit
    }
    val out = Array(3) { FloatArray(W * H) }
    IntStream.range(0, 3).parallel().forEach { c ->
        val halo = boxBlur(gas[c], W, H, 4)
        val bloom = boxBlur(gas[c], W, H, 26)
        val near = boxBlur(gas[c], W, H, 16)
        val far = boxBlur(gas[c], W, H, 110)
        val o = out[c]
        for (p in 0 until W * H) {
            val at = Point((p % W).toFloat(), (p / W).toFloat())
            val onWall = GLOW * (NEAR * near[p] + FAR * far[p])
            val wall = onWall * plaster(at)
            var l = wall
            if (tube.stroke[p] >= 0) {
                var glass = gas[c][p] / max(tube.cover[p], 1e-3f)
                if (words[tube.stroke[p]].dead) glass += MILK * onWall
                l = wall + (glass - wall) * tube.cover[p]
            }
            o[p] = l + GLOW * (HALO * halo[p] + BLOOM * bloom[p])
        }
    }
    return out
}

// a dull plaster wall, a little uneven
private fun plaster(at: Point) =
    0.5f * (1f + 0.1f * SimplexNoise.noise(at.x / 90f + NZ, at.y / 90f) + 0.05f * SimplexNoise.noise(at.x / 14f + NZ, at.y / 14f + 50f))

fun main(args: Array<String>) {
    val gart = Gart.of("fulgor", W, H)
    val sw = Stopwatch()
    val rnd = seededRandom(SEED)
    val words = script(rnd)
    val tube = StrokeField(W, H)
    words.forEach { tube.add(it.path, TUBE) }
    val light = light(words, tube, GASES)
    val g = gart.gartvas()
    Gartmap(g).use { m ->
        for (p in 0 until W * H) {
            val grain = (hash01(p % W, p / W, SEED) - 0.5f) * GRAIN
            val v = FloatArray(3) { c -> (TONE(light[c][p]) + grain).coerceIn(0f, 1f) }
            m.pixels[p] = argb(1f, v[0], v[1], v[2])
        }
        m.drawToCanvas()
    }
    println("fulgor: seed=$SEED, ${words.size} words, ${words.sumOf { it.path.pointsCount }} nodes, ${sw.ms}ms")

    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
