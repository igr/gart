package pixelmania.tower

import dev.oblac.gart.Gart
import dev.oblac.gart.angle.Radians
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.drawImage
import dev.oblac.gart.gfx.rotate
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.lerp
import dev.oblac.gart.math.rndf
import dev.oblac.gart.math.seededRandom
import org.jetbrains.skia.Point
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.round
import kotlin.random.Random

private val SIZE = pi("size", 1024, 256..16384)
private val SEED = pi("seed", 1)
private val OUT = ps("out", "tower03")

private val STORM = pi("storm", 22)
private val COLS = pi("cols", 5, 1..64)
private val STEP = pf("step", .95f, .1f..9f)
private val REACH = pf("reach", .37f, .01f..9f)
private val TOP = pf("top", 0f, -99f..99f)
private val BOTTOM = pf("bottom", 11f, -99f..99f)

private val TOWERS = pi("towers", 4, 2..64)
private val FADES = pf("fades", .9f, .05f..40f)
private val DARK = pf("dark", 3f, .1f..9f)
private val LIGHT = pf("light", .64f, .1f..9f)
private val SHADE = pf("shade", .6f, 0f..1f)

private class Slice(val start: Float, val lean: Float)

private class Twirl(val eye: Point, val turn: Float, val reach: Float) {
    fun undo(p: Point): Point {
        val far = p.distanceTo(eye) / reach
        return if (far > 4) p else p.rotate(Radians(turn * exp(-far * far)), eye.x, eye.y)
    }
}

private class Column(index: Int, rnd: Random) {
    private val left = round(index * GRAINS / COLS.toFloat())
    private val width = round((index + 1) * GRAINS / COLS.toFloat()) - left
    private val dark = if (index % 2 == 0) DARK else LIGHT
    private val towers = rnd.nextInt(2, TOWERS + 1)
    private val slices = List(64) { Slice(rnd.nextFloat(), rnd.rndf(-.1f, .1f)) }

    private val twirls = buildList {
        val tall = GRAINS / width
        var spin = if (rnd.nextBoolean()) 1 else -1
        val flip = if (rnd.nextBoolean()) 1 else -1
        var y = -rnd.rndf(STEP)
        while (y < tall + REACH * 2) {
            val turn = lerp(TOP, BOTTOM, (y / tall).coerceIn(0f, 1f)) * rnd.rndf(.8f, 1.2f)
            val eye = Point(.5f + rnd.rndf(-.12f, .12f), y)
            add(Twirl(eye, turn * spin, REACH * rnd.rndf(.7f, 1.3f)))
            y += STEP * rnd.rndf(.85f, 1.15f)
            spin *= flip
        }
    }

    fun tone(at: Point): Float {
        val p = twirls.fold(Point((at.x - left) / width, at.y / width)) { p, twirl -> twirl.undo(p) }
        val x = lerp(.03f, .97f, p.x) * towers
        val across = x.mod(1f)
        val slice = slices[floor(x).toInt().mod(slices.size)]
        val down = p.y * FADES + slice.start + slice.lean * (across - .5f)
        return down.mod(1f).pow(dark) * (1 - SHADE * exp(-across * 3.2f))
    }
}

private val weather = seededRandom(STORM).apply { repeat(COLS) { nextFloat() } }
private val columns = List(COLS) { Column(it, weather) }

fun main(args: Array<String>) {
    val gart = Gart.of("tower03", SIZE, SIZE)
    println(gart)

    val g = gart.gartvas()
    val c = g.canvas
    c.scale(SIZE / GRAINS.toFloat(), SIZE / GRAINS.toFloat())
    c.drawImage(grains(SEED) { at, rnd ->
        columns[(at.x * COLS / GRAINS).toInt()].tone(at.offset(rnd.rndf(-.5f, .5f), rnd.rndf(-.5f, .5f)))
    }.image())

    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
