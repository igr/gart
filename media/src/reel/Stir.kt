package reel

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.MemPixels
import dev.oblac.gart.SampleMode
import dev.oblac.gart.gfx.center
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.io.pi
import dev.oblac.gart.marbling.Comb
import dev.oblac.gart.marbling.Ink
import dev.oblac.gart.marbling.Marbling
import dev.oblac.gart.marbling.MarblingOp
import dev.oblac.gart.marbling.Whirl
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.rndsgn
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.random.Random

private val aa = pi("aa", 2, 1..4)  // samples a side. 3 is smoother in the tight spirals and takes three times as long
private const val SPAN = 0.5f       // one pull takes this much of the stirring, so a few are always on at once
private const val FLOOD = 1500f     // px, enough to reach every corner from the picture

/**
 * The card is wet ink. It gets stirred, the work runs in while nobody can tell what is what, then
 * every pull is taken back, the last one first. What comes out is the other card.
 */
class Stir(private val cards: Cards, rng: Random) : Change {
    private val pulls: List<(Float) -> MarblingOp> = spots(rng).map { at ->
        val way = rng.rndsgn()
        if (rng.nextFloat() < 0.75f) whirl(at, way, rng) else comb(at, way, rng)
    }

    // apart from each other, or they all end in one knot
    private fun spots(rng: Random): List<Point> {
        val n = rng.between(5, 7)
        val found = ArrayList<Point>()
        var apart = 330f
        while (found.size < n) {
            val p = Point(rng.between(0.12f, 0.88f) * W, rng.between(0.16f, 0.76f) * H)
            if (found.all { it.distanceTo(p) > apart }) found += p else apart *= 0.999f
        }
        return found
    }

    private fun whirl(at: Point, way: Int, rng: Random): (Float) -> MarblingOp {
        val r = rng.between(90f, 260f)
        val z = rng.between(700f, 1500f) * way
        val c = rng.between(70f, 150f)
        return { s -> Whirl(at.x, at.y, r, z * s, c) }
    }

    private fun comb(at: Point, way: Int, rng: Random): (Float) -> MarblingOp {
        val along = Vec2.of(rng.between(0f, PIf))
        val z = rng.between(260f, 520f) * way
        val c = rng.between(40f, 90f)
        val gap = rng.between(150f, 260f)
        val tines = FloatArray(5) { (it - 2) * gap }
        return { s -> Comb(at.x, at.y, along, z * s, c, tines, 22f, 420f) }
    }

    private val d = Dimension(W, H)
    private val a = Gartvas(d)
    private val b = Gartvas(d)
    private val words = Gartmap(a)
    private val work = Gartmap(b)
    private val bathed = MemPixels(d)
    private val middle = cards.work.rect.center()

    override fun frame(m: Moment): IntArray {
        cards.first(a.canvas, m)
        words.updatePixelsFromCanvas()
        cards.last(b.canvas, m)
        work.updatePixelsFromCanvas()

        // the work is a drop that grows on the card as it was before any stirring. so it comes in
        // along all the spirals at once
        val drop = FLOOD * ease(ramp(0.36f, 0.60f, m.u))
        val bath = Marbling(Ink { x, y ->
            val from = if (hypot(x - middle.x, y - middle.y) < drop) work else words
            from.sampleBilinear(crisp(x - 0.5), crisp(y - 0.5), SampleMode.CLAMP, paper)
        })
        val stirred = if (m.u < 0.5f) m.u * 2 else (1f - m.u) * 2
        val gap = (1f - SPAN) / (pulls.size - 1)
        pulls.forEachIndexed { i, pull ->
            val s = ease((stirred - i * gap) / SPAN)
            if (s > 0f) bath.add(pull(s))
        }
        bath.render(bathed, aa)
        return bathed.pixels
    }

    // plain bilinear made the card soft while it was stirred, and on the last frame it snapped into
    // focus. this only blends near the edge of a px, so a card at rest comes out untouched
    private fun crisp(x: Double): Double {
        val px = floor(x)
        return px + ((x - px - 0.5) * aa + 0.5).coerceIn(0.0, 1.0)
    }
}
