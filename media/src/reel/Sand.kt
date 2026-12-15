package reel

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.alpha
import dev.oblac.gart.color.unpremultiply
import dev.oblac.gart.gfx.lerp
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.rndf
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.vector.Vec2
import dev.oblac.gart.vector.Vec3
import org.jetbrains.skia.Point
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal const val GRAIN = 9        // px. 3 looked like real sand, but squeezed the way instagram does it went to gray mush
private const val SPECK = 6         // px, for the words. the code has thin letters
private const val INKED = 0.3f      // a speck needs this much ink in its cell
private const val COLORS = 6        // layers of sand, at most
private const val ALIKE = 0.004f    // two colors nearer than this are one layer
private const val FALL = 55_000f    // px, how hard the words fall. times u squared
private const val BUNCHES = 60
private const val FLIGHT = 0.20f    // of the change, how long one grain is in the air

/**
 * The words are dust and fall off the page. The work comes up from below as sand, every grain of the
 * picture sorted by color into dunes. Then the dunes fly up one color after the other and each grain
 * goes to its place, like a screen print that gets its inks one by one.
 */
class Sand(private val cards: Cards, private val rng: Random) : Change {
    // a grain of the picture. until it is home it has one clean color, home it is its own bit of the picture
    private class Grain(val home: Point, val bed: Point, val sway: Vec2, val leaves: Float, val color: Int)

    // a speck of the words
    private class Speck(val at: Point, val color: Int, val falls: Float, val drift: Float)

    private val work = cards.work
    private val offX = rng.nextFloat() * 100f
    private val offY = rng.nextFloat() * 100f
    private fun noise(x: Float, y: Float) = SimplexNoise.noise(x + offX, y - offY)

    private val g = Gartvas(Dimension(W, H))
    private val map = Gartmap(g)

    private val words = sheet(1f)
    private val wordsBack = sheet(0f)
    private val specks = specks(words)
    private val specksBack = specks(wordsBack)
    private val grains = layDown()

    // ---- the words

    private fun sheet(typed: Float): IntArray {
        val g = Gartvas(Dimension(W, H))
        cards.words.draw(g.canvas, typed)
        return Gartmap(g).pixels
    }

    private fun specks(sheet: IntArray): List<Speck> = buildList {
        for (y in 0..H - SPECK step SPECK) for (x in 0..W - SPECK step SPECK) {
            val cell = List(SPECK * SPECK) { sheet[(y + it / SPECK) * W + x + it % SPECK] }
            val darkest = cell.maxBy { alpha(it) }
            if (alpha(darkest) == 0) continue
            val falls = 0.015f + 0.11f * (0.5f + 0.5f * noise(x / 230f, y / 230f)) + rng.rndf(0.035f)
            // a cell with only a hair of ink in it has nothing to drop, it just goes
            val full = cell.sumOf { alpha(it) } > INKED * 255 * cell.size
            val color = if (full) unpremultiply(darkest) or 0xFF000000.toInt() else 0
            add(Speck(Point(x.toFloat(), y.toFloat()), color, falls, rng.between(-260f, 260f)))
        }
    }

    // ---- the dunes ---------

    private fun layDown(): List<Grain> {
        val cols = work.d.w / GRAIN
        val n = cols * (work.d.h / GRAIN)
        val homes = List(n) { Point(work.rect.left + it % cols * GRAIN, work.rect.top + it / cols * GRAIN) }
        val inks = List(n) { i ->
            lab(work.pixels[i % cols * GRAIN + GRAIN / 2, i / cols * GRAIN + GRAIN / 2])
        }
        val layers = layers(inks)
        val ground = ground(n)

        val grains = ArrayList<Grain>(n)
        var from = 0
        layers.forEachIndexed { k, layer ->
            // both sides in bunches, left to right and top to bottom, so neighbours travel together
            val beds = bunched(ground.subList(from, from + layer.ids.size)) { it }
            val mine = bunched(layer.ids) { homes[it] }
            from += layer.ids.size
            mine.forEachIndexed { i, id ->
                val bed = beds[i]
                val wave = 0.5f + 0.5f * noise(bed.x / 420f, k * 5f)
                grains += Grain(
                    home = homes[id],
                    bed = bed,
                    sway = Vec2(190f * noise(bed.x / 300f, bed.y / 300f + 40f), 120f * noise(bed.x / 300f + 40f, bed.y / 300f)),
                    // neighbours leave nearly together. loose grains all over are what the squeezing kills
                    leaves = 0.50f + 0.17f * k / max(1, layers.size - 1) + 0.07f * wave + rng.rndf(0.015f),
                    color = nearest(id, cols, layer.color),
                )
            }
        }
        return grains
    }

    private fun <T> bunched(all: List<T>, at: (T) -> Point): List<T> =
        all.sortedBy { at(it).x }.chunked(max(1, all.size / BUNCHES)).flatMap { b -> b.sortedBy { at(it).y } }

    // the lowest places under a dune line, from the top layer down. the second noise bends the layers
    private fun ground(n: Int): List<Point> {
        class Place(val at: Point, val depth: Float)

        fun dune(x: Float) = 150f * noise(x / 760f, 3f) + 40f * noise(x / 250f, 9f)
        return buildList {
            for (y in H / 5 / GRAIN * GRAIN until H step GRAIN) for (x in 0 until W step GRAIN) {
                add(Place(Point(x.toFloat(), y.toFloat()), y - dune(x.toFloat())))
            }
        }.sortedByDescending { it.depth }.take(n)
            .sortedBy { it.depth + 90f * noise(it.at.x / 620f, it.at.y / 420f) + 26f * noise(it.at.x / 170f, it.at.y / 170f) }
            .map { it.at }
    }

    private class Layer(val color: Vec3, val ids: List<Int>)

    // the layers lie in any order, only the one most like our paper is always the lowest. it flies last,
    // up there you cant see it anyway
    private fun layers(inks: List<Vec3>): List<Layer> {
        val means = inksOf(List(3000) { inks.random(rng) }, COLORS, ALIKE)
        val ids = inks.indices.groupBy { i -> means.indices.minBy { far(means[it], inks[i]) } }
        val layers = ids.map { (k, v) -> Layer(means[k], v) }.shuffled(rng)
        val pale = layers.minBy { far(it.color, lab(paper)) }
        return layers - pale + pale
    }

    // the px of a grain most like its layer. an edge grain has two colors in it and left dirt in the dunes
    private fun nearest(id: Int, cols: Int, layer: Vec3): Int = (0 until GRAIN * GRAIN).map {
        work.pixels[id % cols * GRAIN + it % GRAIN, id / cols * GRAIN + it / GRAIN]
    }.distinct().minBy { (lab(it) - layer).length() }

    // ---- a frame

    override fun frame(m: Moment): IntArray {
        val c = g.canvas
        c.clear(paper)
        val gone = 1f - ease(ramp(0.10f, 0.26f, m.u))
        val there = ease(ramp(0.36f, 0.56f, m.u))
        cards.field.draw(c, m) { cards.words.room[it].at(gone) * cards.workRoom[it].at(there) }
        work.sign(c, ramp(0.80f, 0.995f, m.u))
        map.updatePixelsFromCanvas()
        val page = map.pixels

        if (m.typed < 1f) dust(page, specksBack, wordsBack, m) else dust(page, specks, words, m)
        for (s in grains) if (m.u <= s.leaves || m.u >= s.leaves + FLIGHT) lies(page, s, m)
        for (s in grains) if (m.u > s.leaves && m.u < s.leaves + FLIGHT) {
            val v = ease((m.u - s.leaves) / FLIGHT)
            stamp(page, lerp(s.bed, s.home, v).offset(s.sway * sin(PIf * v)), GRAIN, s.color)
        }
        return page
    }

    private fun dust(page: IntArray, specks: List<Speck>, sheet: IntArray, m: Moment) {
        for (s in specks) {
            val t = m.u - s.falls
            if (t <= 0f) {
                blend(page, s.at, sheet)
                continue
            }
            val y = s.at.y + FALL * t * t
            if (y < H && s.color != 0) stamp(page, Point(s.at.x + s.drift * t, y), SPECK, s.color)
        }
    }

    // home or still in the dune, and the dune comes up from under the page
    private fun lies(page: IntArray, s: Grain, m: Moment) {
        if (m.u > s.leaves) {
            for (i in 0 until GRAIN * GRAIN) {
                val x = s.home.x.toInt() + i % GRAIN
                val y = s.home.y.toInt() + i / GRAIN
                page[y * W + x] = work.pixels[x - work.rect.left.toInt(), y - work.rect.top.toInt()]
            }
            return
        }
        val late = 0.09f * (0.5f + 0.5f * noise(s.bed.x / 500f, 77f))
        val below = 1000f * (1f - ease(ramp(0.05f + late, 0.33f + late, m.u)))
        stamp(page, Point(s.bed.x, s.bed.y + below.roundToInt()), GRAIN, s.color)
    }

    private fun stamp(page: IntArray, p: Point, size: Int, color: Int) {
        val x = p.x.roundToInt()
        val y = p.y.roundToInt()
        for (j in max(0, y) until min(H, y + size)) for (i in max(0, x) until min(W, x + size)) page[j * W + i] = color
    }

    // a speck that has not left yet, with its soft edge
    private fun blend(page: IntArray, p: Point, sheet: IntArray) {
        for (i in 0 until SPECK * SPECK) {
            val at = (p.y.toInt() + i / SPECK) * W + p.x.toInt() + i % SPECK
            page[at] = over(sheet[at], page[at])
        }
    }
}

// premultiplied on opaque
private fun over(top: Int, under: Int): Int {
    val k = 255 - alpha(top)
    fun part(shift: Int) = ((top shr shift and 255) + (under shr shift and 255) * k / 255).coerceAtMost(255) shl shift
    return 0xFF000000.toInt() or part(16) or part(8) or part(0)
}
