package lines.sulcus

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.Circle
import dev.oblac.gart.gfx.drawCircle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.whfast.NBodySystem2D
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.Point
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.pow

/*
 * sulcus - a furrow. a few small suns slide through a field of straight lines, and every line
 * they pass starts to swing.
 *
 * each line is a circle of dust round one heavy star far below the page, cut open and laid flat.
 * dust higher up goes round slower, so it stays behind: over a sun the waves trail off to the left,
 * under it to the right. I never draw a wave. whfast moves the dust, i only join the grains.
 *
 * the colour flips at every line, and thats all the black and white there is. where two waves
 * cross it flips twice. the wide band is the furrow: so near a sun no line stays whole, so i leave
 * those out.
 *
 * run: ./gradlew :arts:lines:classes :arts:lines:writeClasspath -q
 *      java @arts/lines/build/classpath.txt -Dheadless=1 lines.sulcus.SulcusKt
 */
private val SIZE = pi("size", 1200, 256..16384)
private val SUNS = pi("suns", 1, 1..4)
private val SEED = pi("seed", if (SUNS == 1) 18 else 9) // where they are and how big. 10 is the same sun, low
private val LINES = pi("lines", 64, 10..400)
private val NEAR = pf("near", 2.8f, 2.2f..8f)   // the first line, in suns from the middle of a sun. 2.8 tangles, at 3.6 the waves hardly touch
private val LONG = pf("long", 4f, 1f..20f)      // how much the ring is squeezed along the page. 6 is short busy waves
private val FURROW = ps("furrow", "dark")       // dark | light, round the first sun. the others take what comes
private val OUT = ps("out", "sulcus")

private const val SS = 3
private const val HALF = 0.08                   // half the page, on the way to the star. 0.04 gives nearly the same page
private const val STEPS = 60                    // a round
private val ROUNDS = ceil(3.5f * LONG).toInt()  // by then the slowest waves are over the edge

private val light = BwColors.warmPaper
private val dark = BwColors.warmBlack1
private val red = RetroColors.red01

// the page goes from -1 to 1, both ways
private val suns = roll()

private val track = suns.fold(NBodySystem2D().addCentralBody(1f)) { system, sun ->
    val mass = 3 * (sun.radius * HALF).pow(3)   // a sun is as big as its reach
    val now = sun.x * HALF * LONG
    system.addCircularOrbit(ring(sun.y).toFloat(), mass.toFloat(), (now - turned(sun.y, 1 + mass)).toFloat())
}.track(TAUf / STEPS, ROUNDS * STEPS)

private fun ring(y: Float) = 1 - y * HALF

// how far round something at this height goes by itself
private fun turned(y: Float, pull: Double = 1.0) = ROUNDS * TAUf * pull.pow(0.5) * ring(y).pow(-1.5)

// two furrows must not run into one
private fun roll(): List<Circle> {
    val rnd = seededRandom(SEED)
    fun sun() = Circle(rnd.between(-0.6f, 0.6f), rnd.between(-0.7f, 0.7f), rnd.between(0.03f, 0.06f))
    fun List<Circle>.apart() = all { a -> all { b -> a === b || abs(a.y - b.y) > (NEAR + 1) * (a.radius + b.radius) && abs(a.x - b.x) > 0.3f } }
    return generateSequence { List(SUNS) { sun() } }.take(100_000).firstOrNull { it.apart() } ?: error("no room for $SUNS suns")
}

// one line, a bit longer than the page
private fun line(y: Float): List<Point> = List(SIZE + 1) { i ->
    val grain = track.grain(ring(y), (2.3 * i / SIZE - 1.15) * HALF * LONG - turned(y))
    track.carry(grain)
    Point((grain.angle / (HALF * LONG)).toFloat(), ((1 - grain.distance) / HALF).toFloat())
}

fun main(args: Array<String>) {
    val gart = Gart.of("sulcus", SIZE, SIZE)
    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    draw(big.canvas, big.d)
    val g = big.downsample(ss)

    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}

private fun draw(c: Canvas, d: Dimension) {
    val rows = List(LINES) { (2f * it + 1) / LINES - 1 }.filter { y -> suns.none { abs(y - it.y) < NEAR * it.radius } }
    val lines = rows.parallelStream().map { line(it) }.toList()

    // with an odd number of lines over it the first furrow is ink, else it is paper
    val inked = rows.count { it < suns.first().y } % 2 == 1
    val ink = if (inked == (FURROW == "dark")) dark else light
    c.clear(if (ink == dark) light else dark)
    c.translate(d.cx, d.cy)
    c.scale(d.cx, d.cy)

    // every line closes far under the page
    val field = PathBuilder(PathFillMode.EVEN_ODD)
    for (line in lines) {
        field.moveTo(line.first())
        line.forEach { field.lineTo(it) }
        field.lineTo(line.last().x, 3f).lineTo(line.first().x, 3f).closePath()
    }
    c.drawPath(field.detach(), fillOf(ink))
    suns.forEach { c.drawCircle(it.center, it.radius, fillOf(red)) }
}
