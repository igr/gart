package mora

import dev.oblac.gart.Gart
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.ColorRamp
import dev.oblac.gart.color.Palette
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.drawCircle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.whfast.NBodySystem2D
import org.jetbrains.skia.Point
import java.util.stream.IntStream
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.ln

/*
 * mora - latin for a stay, or a delay. i let go of a grain at every pixel, each on a round path about
 * the sun in the middle. one heavy planet goes round with them. it starts on the right, in the
 * bright rings. the colour is how long the grain stays, until the planet throws it out or eats it.
 *
 * cream is gone at once, red after some rounds, plum held on to the last ones. where its night the
 * grain is still going when i stop: near the sun, far out, and in two eyes on the planets own
 * ring, a sixth of a round before it and a sixth behind.
 *
 * every grain starts on a clean circle, so the swirls are all the planets work. only the small
 * arrows along the bright arm are mine: 24 steps a round is coarse, the planet hops, and every hop
 * leaves an edge. steps=100 takes them away, and i miss them.
 *
 * run: ./gradlew :arts:mathy:classes :arts:mathy:writeClasspath -q
 *      java @arts/mathy/build/classpath.txt -Dheadless=1 mora.MoraKt
 *      -Dzoom=3 goes into the upper eye. thats the second picture, mora-zoom
 */
private val SIZE = pi("size", 1200, 64..12000)
private val MASS = pf("mass", 0.04f, 0.0005f..0.05f) // of the planet, the sun is 1. at 0.01 the ring is calm and the eyes are big. jupiter is 0.001 and thats two thin rings
private val ROUNDS = pi("rounds", 50, 1..2000)
private val STEPS = pi("steps", 24, 12..1000)
private val ZOOM = pf("zoom", 0.86f, 0.2f..1000f)    // every crop is worked out again, so it stays sharp. 1 cuts off what a heavy planet throws out to the right
private val MIDX = pf("midx", if (ZOOM > 1) 0.3f else 0f) // middle of the page. the sun is 0 0, the planet 1 0
private val MIDY = pf("midy", if (ZOOM > 1) 0.95f else 0f)
private val OUT = ps("out", "mora")
private val SS = pi("ss", 2, 1..4)                   // 1 is four times faster, but sandy

private val pal = Palette(0xFFF6E7C8, 0xFFF2B84B, 0xFFE4572E, 0xFFA42A3C, 0xFF45203F, 0xFF14213D)
private val ramp = ColorRamp.of(pal)
private val night = BwColors.midnightBlue

private const val SUN = 0.03
private const val PLANET = 0.02f
private const val FAR = 4
private const val LOOK = 4 // steps between two looks at a grain. at 12 the cream goes flat

private val track = NBodySystem2D().addCentralBody(1f).addCircularOrbit(1f, MASS).track(TAUf / STEPS, ROUNDS * STEPS)
private val reach = cbrt(MASS / 3)          // of the planet. everything in here grows with it
private val half = (1 + 4.4f * reach) / ZOOM
private val quiet = 1 - 3.2f * reach        // nothing nearer to the sun ever gets lost, i tried

// rounds until the grain is gone. null stays
private fun stay(at: Point): Float? {
    val r = hypot(at.x, at.y)
    if (r < quiet) return null
    val grain = track.grain(r.toDouble(), atan2(at.y, at.x).toDouble())
    for (k in LOOK..track.steps step LOOK) {
        track.carry(grain, k - LOOK, k)
        val gone = grain.distance > FAR || grain.distance < SUN || (grain.position - track.at(k, 1)).length() < PLANET
        if (gone) return k.toFloat() / STEPS
    }
    return null
}

fun main(args: Array<String>) {
    val gart = Gart.of("mora", SIZE, SIZE)
    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    val map = gart.gartmap(big)
    val side = big.d.w
    val px = 2 * half / side

    IntStream.range(0, side).parallel().forEach { row ->
        for (col in 0 until side) {
            val rounds = stay(Point(MIDX - half + (col + 0.5f) * px, MIDY + half - (row + 0.5f) * px))
            // half of the lost ones are gone by round 6 of 50, so the log
            map[col, row] = if (rounds == null) night else ramp.colorAt(ln(1 + rounds) / ln(1f + ROUNDS))
        }
    }
    map.drawToCanvas()
    big.canvas.drawCircle(Point((half - MIDX) / px, (half + MIDY) / px), SUN.toFloat() / px, fillOf(pal[0]))
    val g = big.downsample(ss)

    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
