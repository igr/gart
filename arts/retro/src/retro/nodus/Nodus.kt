package retro.nodus

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.drawBorder
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.pixels.boxDownsample
import dev.oblac.gart.tri3d.Camera
import dev.oblac.gart.tri3d.Face
import dev.oblac.gart.tri3d.Mesh
import dev.oblac.gart.tri3d.ZBuffer
import dev.oblac.gart.vector.Vec3
import kotlin.math.cos
import kotlin.math.sin

// nodus. i build a trefoil knot in 3d. x and y trace a loop that goes around
// the center twice. z moves the path toward the camera and away again three
// times. where the lines cross on the page, one passes in front of the other.
//
// i give the path width by laying a short line across it at each step.
// i twist the line around the path by three half turns over the whole loop.
// i mark the stripe edges on each line and join the marks with triangles.
//
// the camera maps the triangles onto the page. closer parts look bigger.
// when two folds cover the same pixel, the z-buffer keeps the color of the
// closer one. i add the red sun last, leaving the gaps between stripes cream.
private val frames = pi("frames", 0, 0..1800) // 0 for the print, 240 for an eight second loop
private val size = pi("size", if (frames == 0) 1440 else 864, 128..8192)
private val ss = pi("ss", 3, 1..4)
private val out = ps("out", "nodus")
private val seed = pi("seed", 12)
private val rng = seededRandom(seed)

private val sunX = pf("sunx", .5f)
private val sunY = pf("suny", .5f)
private val sunR = pf("sunr", .272f, 0f..1f)
private val zoom = pf("zoom", .705f, .1f..1.5f) // .26 shows the whole knot
private val lobe = pf("lobe", .42f, .1f..0.85f)
private val lift = pf("lift", .68f, .1f..1.5f)
private val breadth = pf("breadth", .51f, .05f..0.8f)
private val stripes = pi("stripes", 11, 1..32)
private val weight = pf("weight", .58f, .05f..0.95f)
private val shade = pf("shade", .44f, -1f..1f)

// seed zero looks straight down the hole. other seeds turn the strip in my hands
private fun pose(still: Float) = if (seed == 0) still else rng.between(0f, TAUf)
private val rotation = pf("rot", pose(-.95f))
private val roll = pf("roll", pose(1.67f))
private val phase = pf("phase", pose(0f))
private val axis = pose(0f)
private val tilt = pf("tilt", if (seed == 0) 0f else .3f)
private val wave = pf("wave", .43f, -1f..1f)

private val paper = RetroColors.white01
private val ink = RetroColors.black01
private val red = RetroColors.red01

// one third of a turn brings the same three crossings back
private class Knot(time: Float) {
    private val open = .5f - .5f * cos(TAUf * time)
    private val turn = axis + TAUf * time / 3
    private val width = breadth * (1 - .35f * open)
    val scale = zoom * (1 - .63f * open)
    val sun = sunR * (1 - .15f * open)

    private fun section(t: Float): List<Vec3> {
        val at = Vec3(cos(2 * t) + lobe * cos(t), sin(2 * t) - lobe * sin(t), lift * sin(3 * t))
        val along = Vec3(
            -2 * sin(2 * t) - lobe * sin(t),
            2 * cos(2 * t) - lobe * cos(t),
            3 * lift * cos(3 * t)
        ).normalize()
        // along points down the path. side points across it, parallel to the page.
        // the cross product gives me a second direction at right angles to both.
        // mixing the two lets me turn one edge toward the camera and the other away.
        val side = Vec3(-along.y, along.x, 0f).normalize()
        val twist = roll - .9f * open - 1.5f * t + (wave - .28f * open) * sin(3 * t + phase)
        val across = (side * cos(twist) + along.cross(side) * sin(twist)) * width

        fun edge(u: Float) = (at + across * u).rotateZ(turn).rotateX(tilt + .22f * open).rotateZ(rotation)

        // give more ink to one edge as it rolls under. the outer sliver of
        // paper separates the black stripes where two lengths cross.
        return buildList {
            add(edge(-1.016f))
            for (j in 0 until stripes) {
                val u = (2f * j + 1 - stripes) / stripes
                val half = (weight + shade * sin(twist) * u).coerceIn(.035f, .97f) / stripes
                add(edge(u - half))
                add(edge(u + half))
            }
            add(edge(1.016f))
        }
    }

    fun mesh(cam: Camera): Mesh = Mesh(buildList {
        fun triangle(a: Vec3, b: Vec3, c: Vec3, color: Int) {
            val face = Face(a, b, c, color)
            add(if (cam.isFrontFacing(face)) face else Face(a, c, b, color))
        }

        val steps = maxOf(1440, size)
        val first = section(0f)
        var row = first
        for (i in 1..steps) {
            // odd number of half turns, the last stripe meets the first
            val next = if (i == steps) first.asReversed() else section(TAUf * i / steps)
            for (j in 0 until row.lastIndex) {
                val col = if (j % 2 == 0) paper else ink
                triangle(row[j], row[j + 1], next[j], col)
                triangle(next[j], row[j + 1], next[j + 1], col)
            }
            row = next
        }
    })
}

// the sun changes ink halfway across a stripe. the cuts stay bare paper.
private fun overprint(m: Gartmap, r: Float) {
    val rr = r * r * m.w * m.w
    for (y in 0 until m.h) {
        val dy = y + .5f - sunY * m.h
        for (x in 0 until m.w) {
            val dx = x + .5f - sunX * m.w
            val i = y * m.w + x
            m.pixels[i] = when {
                m.pixels[i] == paper -> paper
                dx * dx + dy * dy < rr -> red
                m.pixels[i] == ink -> ink
                else -> paper
            }
        }
    }
}

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    if (frames > 0) require(size % 2 == 0) { "video needs an even size" }
    val count = maxOf(1, frames)
    val gart = Gart.of("nodus", size, size, 30)
    val k = gart.fitSupersample(ss)
    val big = gart.supersampled(k)
    val w = big.d.w
    val z = ZBuffer(w, w)
    val g = gart.gartvas()
    val movie = if (frames > 0) gart.movie(name = out.ensureExtension("mp4")) else null

    Gartmap(big).use { sheet ->
        Gartmap(g).use { print ->
            repeat(count) { frame ->
                val knot = Knot(frame.toFloat() / count)
                val cam = Camera(big.d.cx, big.d.cy, w * knot.scale, 14f)
                z.clear()
                z.rasterize(cam, knot.mesh(cam))
                big.canvas.clear(0)
                z.drawTo(big.canvas, 0f, 0f)
                sheet.updatePixelsFromCanvas()
                overprint(sheet, knot.sun)
                boxDownsample(sheet.pixels, k, print)
                print.drawToCanvas()
                g.canvas.drawBorder(g.d, size * .04f, paper)
                movie?.addFrame(g)
            }
        }
    }

    if (movie == null) {
        gart.saveImage(g, out.ensureExtension())
        if (!headless) gart.window().showImage(g)
    } else {
        gart.saveMovie(movie)
        if (!headless) gart.window().show { c, _, f -> c.drawImage(movie[(f.frame % frames).toInt()], 0f, 0f) }
    }
}
