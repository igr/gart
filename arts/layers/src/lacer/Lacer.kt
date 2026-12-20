package lacer

import dev.oblac.gart.Gart
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.colonization.Node
import dev.oblac.gart.colonization.SpaceColonization
import dev.oblac.gart.fx.Paper
import dev.oblac.gart.fx.PaperSurface
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.printOnPaper
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.Circle
import dev.oblac.gart.gfx.contains
import dev.oblac.gart.gfx.isInside
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.hashgrid.BucketGrid
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.noise.SimplexNoise.noise
import dev.oblac.gart.noise.fbm
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * lacer - latin for torn. three posters hang one over the other and somebody tore at them, so the
 * old ones show again. under all of them is bare paper with a red disc.
 *
 * nobody drew the zigzags, they are grown. branches come up from a row of roots under the page and
 * look for food, SpaceColonization in the lib does that. a stripe is every spot that is equally far
 * from the roots, when you walk fast along a branch and slow beside it. so each branch pulls the
 * stripes up to a point, and where one stops or splits the zigzag trips. i never draw the branches.
 *
 * run: ./gradlew :arts:layers:classes :arts:layers:writeClasspath -q
 *      java @arts/layers/build/classpath.txt -Dheadless=1 lacer.LacerKt
 */
private val SIZE = pi("size", 1200, 256..16384)
private val SEED = pi("seed", 1)            // other branches, so other zigzags
private val FOOD = pf("food", 1f, 0.3f..1f) // the share of it i leave on the page. less, and the zigzags trip more
private val TEAR = pf("tear", 0f)           // any other number tears them again
private val OUT = ps("out", "lacer")

private const val SS = 3
private const val W = 1200f // everything below is in px of this page
private const val EDGE = 80f
private const val ROOTS = W + 60
private const val STEP = 5f

private val ink = BwColors.warmBlack1
private val paper = BwColors.parchment
private val red = RetroColors.red01
private val disc = Circle(W / 2, 0.46f * W, 0.31f * W)

// a step of a branch, from its tip back to where it came from. way is how far the tip is from the root
private class Twig(val tip: Point, val back: Vec2, val long: Float, val way: Float)

// slow is the price of a step beside the branches, band is how wide a stripe is in steps
private class Zigzag(teeth: Int, sight: Float, eat: Float, gap: Float, short: Float, val slow: Float, val band: Float) {
    private val twigs = grow(teeth, sight, eat, gap, short)
    private val near = BucketGrid(-EDGE, -EDGE, 30f, 46, 46)
    private val lean = 1 / sqrt(slow * slow - 1) // the best spot to step off a branch is a bit before the nearest one

    init {
        twigs.forEachIndexed { i, twig -> near.add(i, twig.tip.x, twig.tip.y, STEP) }
        near.seal()
    }

    fun stripe(p: Point) = (way(p) / band).toInt()

    private fun way(p: Point): Float {
        val col = near.col(p.x)
        val row = near.row(p.y)
        var best = Float.MAX_VALUE
        var ring = 0
        // nothing beats a branch straight down to the roots, so at some ring i can stop looking
        while (ROOTS - p.y + (slow - 1) * (ring - 1) * near.cs < best) {
            val more = near.ring(col, row, ring++) { cell ->
                near.forEachIn(cell) { best = minOf(best, way(p, twigs[it])) }
            }
            if (!more) break
        }
        return best
    }

    private fun way(p: Point, twig: Twig): Float {
        val off = twig.tip.vecTo(p)
        val along = off.dot(twig.back)
        val beside = abs(off.cross(twig.back))
        val s = (along + beside * lean).coerceIn(0f, twig.long)
        return twig.way - s + slow * sqrt((along - s) * (along - s) + beside * beside)
    }
}

// food lies about a gap apart. a branch sees it from sight away and has it at eat
private fun grow(teeth: Int, sight: Float, eat: Float, gap: Float, short: Float): List<Twig> {
    val rnd = Random(SEED) // not seededRandom, this is the one that grew the page i like
    val page = Rect(-EDGE, -EDGE, W + EDGE, W + EDGE)
    val tree = SpaceColonization(sight, eat, STEP, jitter = 0.15f, rnd = rnd, allowed = { page.contains(it) })
    val n = ceil((W + 120) / gap).toInt()
    for (i in 0 until n * n) {
        val food = Point((i % n) * gap - 60 + rnd.nextFloat() * gap, (i / n) * gap - 60 + rnd.nextFloat() * gap)
        if (rnd.nextFloat() < FOOD) tree.addAttractor(food)
    }
    repeat(teeth) { tree.addRoot((W + 80) * (it + 0.5f) / teeth - 40, ROOTS) }
    tree.grow()

    // short side branches only make the stripes nervous, so they go
    tree.canalize(STEP)
    val twigs = mutableMapOf<Node, Twig>()
    for (node in tree.nodes) {
        val from = node.parent ?: continue
        if (from.parent != null && from !in twigs) continue
        val tall = node.thickness + STEP
        if (tall < from.thickness && tall < short) continue
        val back = node.position.vecTo(from.position)
        val long = back.length()
        twigs[node] = Twig(node.position, back / long, long, (twigs[from]?.way ?: 0f) + long)
    }
    return twigs.values.toList()
}

// a poster with its torn edge on top. spot is where that edge lives in the noise
private class Sheet(val top: Float, val lean: Float, spot: Float, val print: (Point) -> Int) {
    private val spot = spot + TEAR

    private fun edge(x: Float) = W * (top + lean * (x / W - 0.5f) + 0.07f * fbm(x * 0.0021f + spot, spot * 1.7f, 6, 2.2f, 0.52f))

    // less than 0 is over the edge
    fun under(p: Point) = p.y - edge(p.x) + 3f * noise(p.x * 0.11f + spot, p.y * 0.11f) + 1.6f * noise(p.x * 0.35f, p.y * 0.35f + spot)

    // the print comes off first, so along the edge you see the inside of the paper
    fun bare(p: Point) = 13f * (0.9f + 1.1f * fbm(p.x * 0.012f + spot * 2, p.y * 0.012f, 4, 2.2f, 0.55f)).coerceAtLeast(0.12f)
}

private val sea = Palette(0xFF14213D, 0xFF235A7C, 0xFF8FD0B4) + paper + red
private val warm = Palette.of(RetroColors.maroon01, red, RetroColors.amber01, paper)
private val bw = Palette.of(ink, paper)

private val small = Zigzag(teeth = 9, sight = 140f, eat = 60f, gap = 36f, short = 60f, slow = 2.6f, band = 40f)
private val large = Zigzag(teeth = 5, sight = 230f, eat = 110f, gap = 60f, short = 110f, slow = 2.2f, band = 60f)

// the oldest first. its the same print as the newest, flipped
private val sheets = listOf(
    Sheet(0.4f, 0.06f, 11.3f) { bw.safe(small.stripe(Point(W - it.x, it.y + 200))) },
    Sheet(0.5f, 0.02f, 105.5f) { warm.safe(large.stripe(it)) },
    Sheet(0.6f, -0.05f, 58.4f) { sea.safe(small.stripe(it)) },
)

fun main(args: Array<String>) {
    val gart = Gart.of("lacer", SIZE, SIZE)
    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    val map = gart.gartmap(big)
    val side = big.d.w

    IntStream.range(0, side).parallel().forEach { row ->
        for (col in 0 until side) map[col, row] = look(Point((col + 0.5f) * W / side, (row + 0.5f) * W / side))
    }
    map.drawToCanvas()
    val g = big.downsample(ss)
    printOnPaper(g, PaperSurface(SEED, Paper(felt = null).scaled(SIZE / W)), BwColors.bg01, ink, 0.07f)

    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}

private fun look(p: Point): Int {
    var shade = 0f
    for (sheet in sheets.asReversed()) {
        val under = sheet.under(p)
        if (under < 0) {
            shade = max(shade, 0.5f * exp(under / 9))
            continue
        }
        val bare = sheet.bare(p)
        val colour = if (under < bare) lerpColor(paper, ink, 0.05f * (1 - under / bare)) else sheet.print(p)
        return lerpColor(colour, ink, shade)
    }
    return lerpColor(if (p.isInside(disc)) red else BwColors.strawPaper, ink, shade)
}
