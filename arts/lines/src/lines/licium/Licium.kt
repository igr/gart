package lines.licium

import dev.oblac.gart.Gart
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.color.lumOf
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.util.Stopwatch
import org.jetbrains.skia.PathBuilder
import kotlin.math.max
import kotlin.random.Random

/*
 * licium - shuffled threads that a comb puts in order. every thread has its place in the
 * gradient, and at the top none of them is in it. each row is one pass of a comb sort: two
 * threads a gap apart swap if they are the wrong way round. the gap gets smaller every row,
 * so the long crossings are at the top and the last rows only fix neighbours.
 *
 * run: ./gradlew :arts:lines:classes :arts:lines:writeClasspath -q
 *      java @arts/lines/build/classpath.txt -Dheadless=1 lines.licium.LiciumKt
 */
private const val W = 1024 // the page i draw on. the canvas scales it up to size
private const val H = 1024
private val size = pi("size", 1024, 256..16384) // px a side. licium-print.sweep makes it big
private val SEED = pi("seed", 2)
private val OUT = ps("out", "licium")
private val SS = pi("ss", 2, 1..4)

private val THREADS = pi("threads", 56, 8..200)
private val SHRINK = pf("shrink", 1.3f, 1.05f..3f) // the gap divides by this each row. 1.1 is many soft rows, 2 leaves a lot to the end

private const val MARGIN = 70f
private const val REST = 0.35f // part of a row where the threads hang straight
private const val FAT = 0.72f

private val PAL = Palettes.coolPalette(pi("pal", 183, 1..258))
private val GROUND = PAL.darkest()

private val INKS = PAL.filter { lumOf(it) > lumOf(GROUND) + 40 }.let { if (it.size > 1) it else PAL.filter { ink -> ink != GROUND } }

// rows[r][slot] = the thread in that slot after r passes
private fun comb(rnd: Random): List<IntArray> {
    val v = IntArray(THREADS) { it }
    for (i in THREADS - 1 downTo 1) {
        val j = rnd.nextInt(i + 1)
        val t = v[i]
        v[i] = v[j]
        v[j] = t
    }
    val rows = arrayListOf(v.clone())
    var gap = THREADS
    var done = false
    while (!done) {
        gap = max(1, (gap / SHRINK).toInt())
        done = gap == 1 // a gap of 1 with no swap means sorted
        for (i in 0 until THREADS - gap) if (v[i] > v[i + gap]) {
            val t = v[i]
            v[i] = v[i + gap]
            v[i + gap] = t
            done = false
        }
        rows += v.clone()
    }
    return rows
}

fun main(args: Array<String>) {
    val gart = Gart.of("licium", size, size)
    val sw = Stopwatch()
    val rnd = seededRandom(SEED)

    val rows = comb(rnd)
    // turned round: slot[r][thread]
    val slot = rows.map { row -> IntArray(THREADS).also { s -> row.forEachIndexed { i, thread -> s[thread] = i } } }

    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    val c = big.canvas
    c.clear(GROUND)
    c.scale(big.d.wf / W, big.d.wf / W)

    val wide = (W - 2 * MARGIN) / THREADS
    val tall = (H - 2 * MARGIN) / (rows.size - 1 + REST)
    val rest = tall * REST
    // low threads first, so the warm end of the gradient crosses on top
    for (thread in 0 until THREADS) {
        fun x(r: Int) = MARGIN + (slot[r][thread] + 0.5f) * wide
        val p = PathBuilder()
        p.moveTo(x(0), MARGIN)
        for (r in rows.indices) {
            val y = MARGIN + r * tall
            p.lineTo(x(r), y + rest)
            val mid = y + rest + (tall - rest) / 2
            if (r < rows.size - 1) p.cubicTo(x(r), mid, x(r + 1), mid, x(r + 1), y + tall)
        }
        val path = p.detach()
        c.drawPath(path, strokeOf(GROUND, wide)) // the dark edge is what makes a crossing read as over and under
        c.drawPath(path, strokeOf(INKS.sample(thread / (THREADS - 1f)), wide * FAT))
    }

    val g = big.downsample(ss)
    gart.saveImage(g, OUT.ensureExtension())
    println("licium: seed=$SEED, $THREADS threads, ${rows.size - 1} rows, ${sw.ms}ms")
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
