package reel

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.space.ColorOKLAB
import dev.oblac.gart.gfx.contains
import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.lerp
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.lerp
import dev.oblac.gart.math.rndf
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.vector.Vec3
import dev.oblac.gart.vector.average
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.Point
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val OPEN = 58f     // a slit this wide meets its neighbours, so nothing of the paper is left between
private const val LIGHT = 285f   // radius of the light, px
private const val AJAR = 0.07f   // where the light was the slits stay this open. its the color that stays, not the picture

/**
 * Every small line is a slit in the paper. First the words close up into lines. Then a light stops
 * at two places of the work and the slits open under it, and at the end it opens all of them.
 */
class Slits(private val cards: Cards, rng: Random) : Change {
    private class Slit(val at: Point, val lag: Float, val inPicture: Boolean, val overWork: Boolean, val lit: Float)

    private class Light(val at: Point, val r: Float, val soft: Float)

    private val stops = details(cards.work, rng)
    private val off = rng.nextFloat() * 100f

    private val slits = cards.field.marks.map { p ->
        Slit(
            at = p,
            lag = 0.5f + 0.5f * SimplexNoise.noise(p.x / 420f + off, p.y / 420f),
            inPicture = cards.work.rect.contains(p),
            overWork = cards.work.things.any { distanceTo(it, p) < 34f },
            lit = (0..320).map { it / 500f }.firstOrNull { u -> light(u).let { it.r > 5f && p.distanceTo(it.at) < it.r } } ?: 9f,
        )
    }

    private val g = Gartvas(Dimension(W, H))
    private val map = Gartmap(g)

    private val knife = strokeOf(ink, OPEN).apply { strokeCap = PaintStrokeCap.ROUND }

    private fun light(u: Float): Light {
        val over = ease(ramp(0.42f, 0.54f, u))
        val all = ramp(0.64f, 0.96f, u).let { it * it * (3 - 2 * it) }
        val blink = 1f - 0.5f * sin(PIf * over)  // half closed while it moves, like an eye
        val r = LIGHT * ease(ramp(0.14f, 0.28f, u)) * blink
        return Light(lerp(stops[0], stops[1], over), r + 1700f * all, 190f + 420f * all)
    }

    override fun frame(m: Moment): IntArray {
        val light = light(m.u)
        val settle = ease(ramp(0.70f, 0.95f, m.u))
        val shut = slits.map { 1f - smoothstep(it.lag * 0.10f, it.lag * 0.10f + 0.12f, m.u) }
        val open = slits.map {
            val under = if (light.r < 1f) 0f else 1f - smoothstep(light.r - light.soft, light.r + 10f, it.at.distanceTo(light.at))
            max(under, AJAR * smoothstep(it.lit, it.lit + 0.04f, m.u))
        }

        val c = g.canvas
        c.clear(paper)
        cards.field.draw(c, m) { i ->
            val room = cards.words.room[i].at(shut[i]) * cards.workRoom[i].at(settle)
            // in the picture the slit takes over from the line as soon as there is any light
            if (slits[i].inPicture) room * Room(1f, 1f - (open[i] * 40f).coerceAtMost(1f)) else room
        }
        through(c, cards.wordsSheet(m)) {
            slits.forEachIndexed { i, s -> if (shut[i] > 0f) cut(c, s.at, m, OPEN * shut[i]) }
        }
        through(c, cards.workSheet) {
            slits.forEachIndexed { i, s -> if (s.overWork && open[i] > 0.005f) cut(c, s.at, m, lerp(WEIGHT, OPEN, open[i].pow(1.35f))) }
        }
        map.updatePixelsFromCanvas()
        return map.pixels
    }

    private fun cut(c: Canvas, p: Point, m: Moment, width: Float) {
        val half = cards.field.lean(p, m)
        knife.strokeWidth = width
        c.drawLine(p.x - half.x, p.y - half.y, p.x + half.x, p.y + half.y, knife)
    }
}

private const val CELL = 15   // the picture is looked at in cells this big
private const val REACH = 10  // and a detail is a disc of them, smaller on a very flat picture

// the two places worth a look: a lot goes on there, and its not like the rest of the picture. color
// counts three times, else the light goes for any black and white corner
private fun details(work: Work, rng: Random): List<Point> {
    class Spot(val at: Point, val worth: Float)

    val cols = work.d.w / CELL
    val rows = work.d.h / CELL
    val cells = List(cols * rows) { i ->
        val c = ColorOKLAB.of(Color4f(work.pixels[(i % cols) * CELL + CELL / 2, (i / cols) * CELL + CELL / 2]))
        Vec3(c.l, c.a * 3, c.b * 3)
    }
    val usual = cells.average()
    val reach = min(REACH, (min(cols, rows) - 1) / 2)
    val spots = buildList {
        for (y in reach until rows - reach step 2) for (x in reach until cols - reach step 2) {
            val disc = buildList {
                for (j in -reach..reach) for (i in -reach..reach) if (i * i + j * j <= reach * reach) add(cells[(y + j) * cols + x + i])
            }
            val mean = disc.average()
            val busy = sqrt(disc.map { (it - mean).dot(it - mean) }.average().toFloat())
            val odd = (mean - usual).length()
            val at = Point(work.rect.left + x * CELL, work.rect.top + y * CELL)
            add(Spot(at, (busy + 1.6f * odd) * rng.rndf(0.8f, 1.2f)))
        }
    }
    val one = spots.maxBy { it.worth }
    val apart = min(work.d.w, work.d.h) * 0.4f
    val two = spots.filter { it.at.distanceTo(one.at) > apart }.maxByOrNull { it.worth } ?: spots.maxBy { it.at.distanceTo(one.at) }
    return listOf(one.at, two.at)
}
