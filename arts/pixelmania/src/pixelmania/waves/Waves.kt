package pixelmania.waves

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.knot.Knot
import dev.oblac.gart.math.rndf
import dev.oblac.gart.math.rndi
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.smooth.chaikinSmooth
import dev.oblac.gart.stipple.stippleVoronoi
import org.jetbrains.skia.*
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.random.Random

private const val W = 1656 // the page all of it is drawn on, the canvas scales it up to size
private const val STEP = 256 // px of the page per wave, they sit a bit wider than that

private val bw = pi("bw", 0, 0..1) == 1 // black dots on white, with waves of its own
private val seed = pi("seed", 638) // the arc all waves hang on and the colour of the dots. any other rolls new waves too
private val high = pi("high", 1024, 256..8192) // how far down the page goes, 1024 is golden. the waves just go on
private val more = pi("more", 50) // rolls the waves past the fifth, for a page over 1024. 50 has a big red valley mid page
private val left = pf("left", 0f, 0f..1656f) // a window on the page, for a frame that is not so wide
private val wide = pf("wide", 1656f, 64f..1656f)
private val size = pi("size", W, 256..16384)  // px of the long side. the print sweeps make it big
private val out = ps("out", if (bw) "waves-bw" else "waves")

private val rnd = seededRandom(seed)

private val k = size / maxOf(wide, high.toFloat()) // px of the canvas for one px of the page

// 4 cuts look round on the screen, a print shows the corners
private val cuts = 4 + ceil(log2(k)).toInt().coerceAtLeast(0)

// a seed per wave, top to bottom. the first wave is off the page, only its shade gets in. one seed
// for all five never got near: a page is some 80 draws, too many to hit at once
private val waveSeeds = if (bw) {
    listOf(-72378706, 177494255, -1560277440, -288270655, 1935750152)
} else {
    listOf(905491601, -263024123, 827260705, 768927147, 2011734682)
}

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("waves", (wide * k).roundToInt(), (high * k).roundToInt())
    println(gart)

    // the shade and the dots stay on the small page at every size. they go px by px, so a bigger
    // page would settle the dots some other way
    val shade = Gartvas(Dimension(W, high))
    val paths = draw(shade.canvas, shade.d)

    val b = Gartmap(shade)
    b.updatePixelsFromCanvas()
    //stippleNoisyDotDensity(b, step = 2, density = 0.2f)
    val points = stippleVoronoi(b, pointCount = 10_000 * high / 1024, iterations = 10, maxRadius = 8f, gamma = 0.4f)

    val g = gart.gartvas()
    val c = g.canvas
    c.scale(k, k)
    c.translate(-left, 0f)

    val pColor = fillOf(Color.BLACK)
    val pl = Palettes.cool24.expand(10)
//    val pl = Palettes.cool19.expand(10)
    if (bw) {
        c.clear(Color.WHITE)
    } else {
        c.clear(pl[0])
    }
    points.forEach { pt ->
        val p = Point(pt.x, pt.y)
        for (i in paths.indices.reversed()) {
            if (p.isBelowPath(paths[i])) {
                val dot = Circle(pt.x, pt.y, pt.radius)
//                c.drawCircle(dot, fillOf(pl[i]))
                if (bw) {
                    c.drawCircle(dot, pColor)
                } else {
                    c.drawCircle(dot, fillOf(pl.safe(dot.radius + rnd.rndf(-0.5, 0.5))))
                }
                break
            }
        }
    }
    paths.forEachIndexed { _, path ->
        if (bw) {
            c.drawPath(path, strokeOfBlack(20f))
        } else {
            c.drawPath(path, strokeOf(20f, pl[pl.size - 2]))
        }
//        c.drawPath(path, strokeOf(20f, pl[index]))
    }

//
//    b.drawToCanvas()
    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

/**
 * Asymmetric arc baseline: rises to a peak in the left half,
 * then descends to finish below where it started.
 */
private fun baselineArc(x: Float, arcHeight: Float, dropOff: Float): Float {
    // Quadratic that passes through (0, 0), peaks around x=0.35, ends at (1, -dropOff)
    // y = ax^2 + bx where y(1) = -dropOff and y'(peakX) = 0
    val peakX = 0.35f
    val a = -dropOff / (1f - 2f * peakX)
    val b = -2f * a * peakX
    val rawY = a * x * x + b * x
    // Scale so peak matches arcHeight
    val rawPeak = a * peakX * peakX + b * peakX
    return if (rawPeak != 0f) rawY * (arcHeight / rawPeak) else 0f
}

private fun generateWaveKnots(rnd: Random, arcHeight: Float, arcDrop: Float): List<Knot> {
    val slots = 22
    val hillCount = rnd.rndi(3, 5)

    // Pick hill positions from quantized slots, ensuring minimum gap of 2 slots
    val available = (1 until slots - 1).toMutableList()
    val hillSlots = mutableListOf<Int>()
    repeat(hillCount) {
        if (available.isEmpty()) return@repeat
        val pick = available.removeAt(rnd.rndi(available.size))
        // remove neighbors to enforce minimum spacing
        available.removeAll { (it - pick).let { d -> d >= -2 && d <= 2 } }
        hillSlots.add(pick)
    }
    hillSlots.sort()

    // Build knots: start → (valley, hill)* → end
    val knots = mutableListOf(Knot(0f, baselineArc(0f, arcHeight, arcDrop)))

    for (i in hillSlots.indices) {
        val hillX = hillSlots[i].toFloat() / slots
        val arc = baselineArc(hillX, arcHeight, arcDrop)
        val hillDy = arc + rnd.rndf(60f, 160f)

        // valley between previous point and this hill
        val prevX = if (i == 0) 0f else hillSlots[i - 1].toFloat() / slots
        val midX = (prevX + hillX) / 2f
        val valleyJitter = (hillX - prevX) * rnd.rndf(-0.15f, 0.15f)
        val valleyX = (midX + valleyJitter).coerceIn(prevX + 0.02f, hillX - 0.02f)
        val valleyArc = baselineArc(valleyX, arcHeight, arcDrop)
        val valleyDy = valleyArc - rnd.rndf(40f, 190f)

        knots.add(Knot(valleyX, valleyDy))
        knots.add(Knot(hillX, hillDy))
    }

    // final valley before end
    val lastHillX = hillSlots.last().toFloat() / slots
    val finalMidX = (lastHillX + 1f) / 2f
    val finalJitter = (1f - lastHillX) * rnd.rndf(-0.15f, 0.15f)
    val finalValleyX = (finalMidX + finalJitter).coerceIn(lastHillX + 0.02f, 0.98f)
    val finalArc = baselineArc(finalValleyX, arcHeight, arcDrop)
    knots.add(Knot(finalValleyX, finalArc - rnd.rndf(40f, 120f)))

    knots.add(Knot(1f, baselineArc(1f, arcHeight, arcDrop)))
    return knots
}

private fun draw(c: Canvas, d: Dimension): MutableList<Path> {
    c.clear(Color.WHITE)

    val pal = Palette.of(Color.BLACK, Color.WHITE).expand(60) + Palette.of(Color.WHITE, Color.WHITE).expand(80)
    val lineCount = ceil(d.hf / STEP).toInt()

    val arcHeight = rnd.rndf(100f, 200f)
    val arcDrop = rnd.rndf(0f, 50f)

    val paths = mutableListOf<Path>()

    for (i in -1 until lineCount) {
        val baseY = STEP.toFloat() * (i) * 1.1f
        val knots = generateWaveKnots(seededRandom(seed + waveSeeds.getOrElse(i + 1) { more + it }), arcHeight, arcDrop)

        repeat(100) { offset ->
            val pts = knots.map { k -> Point(k.x * d.wf, baseY - k.dy + offset * 6) }
            val p = chaikinSmooth(pts, 4).toPath()
            if (offset == 0) {
                paths.add(chaikinSmooth(pts, cuts).toPath())
            }

            val paint = Paint().apply {
                color = pal.safe(i + offset)
                mode = PaintMode.STROKE
                strokeWidth = 7f
            }
            c.drawPath(p, paint)
        }
    }
    return paths
}
