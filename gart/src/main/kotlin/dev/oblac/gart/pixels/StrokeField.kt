package dev.oblac.gart.pixels

import dev.oblac.gart.gfx.points
import dev.oblac.gart.math.length
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathMeasure
import org.jetbrains.skia.PathVerb
import org.jetbrains.skia.Point
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Strokes as per-pixel data, for a piece that shades its strokes itself: a tube, a rope, a ribbon.
 *
 * Each [add] lays one more stroke on top. A stroke that crosses an older stroke, or itself, takes
 * the pixels of the crossing. The buffers hold rows of [w] pixels:
 *
 * - [stroke] is the index of the stroke on top, in the order of the [add] calls. -1 is no stroke.
 * - [part] is the index of the line segment of that stroke.
 * - [along] is the place along the stroke: the length from its start, in px.
 * - [across] is the place across the width: 0 on the centre line, -1 and 1 on the two edges.
 * - [cover] is the share of the pixel that the stroke covers, `0..1`. It is the anti-aliased edge.
 *
 * Segments that are at most [joint] segments apart on one stroke count as one stretch. They share
 * a pixel, so a joint between two segments leaves no notch.
 */
class StrokeField(val w: Int, val h: Int, private val joint: Int = 8) {

    val stroke = IntArray(w * h) { -1 }
    val part = IntArray(w * h)
    val along = FloatArray(w * h)
    val across = FloatArray(w * h)
    val cover = FloatArray(w * h)

    /**
     * The number of strokes added so far.
     */
    var strokes = 0
        private set

    /**
     * Adds each contour of [path] as one stroke of [width] px.
     *
     * A contour of straight lines keeps its own points. A path with curves, or with a closed
     * contour, is cut into points about [step] px apart.
     */
    fun add(path: Path, width: Float, step: Float = 1f) {
        val verbs = path.verbs
        if (verbs.any { it != PathVerb.MOVE && it != PathVerb.LINE }) {
            sample(path, step).forEach { add(it, width) }
            return
        }
        val points = path.points()
        var line = ArrayList<Point>()
        for (k in verbs.indices) {
            if (verbs[k] == PathVerb.MOVE && line.isNotEmpty()) {
                add(line, width)
                line = ArrayList()
            }
            line += points[k]
        }
        add(line, width)
    }

    /**
     * Adds the polyline [line] as one stroke of [width] px. Returns the index of the stroke.
     */
    fun add(line: List<Point>, width: Float): Int {
        val s = strokes++
        val r = width / 2f
        var done = 0f // the length of the segments before this one
        for (i in 0 until line.size - 1) {
            val a = line[i]
            val b = line[i + 1]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val len2 = dx * dx + dy * dy
            val len = sqrt(len2)
            val x0 = max(0, floor(min(a.x, b.x) - r - 1f).toInt())
            val x1 = min(w - 1, ceil(max(a.x, b.x) + r + 1f).toInt())
            val y0 = max(0, floor(min(a.y, b.y) - r - 1f).toInt())
            val y1 = min(h - 1, ceil(max(a.y, b.y) + r + 1f).toInt())
            for (py in y0..y1) for (px in x0..x1) {
                val cx = px + 0.5f
                val cy = py + 0.5f
                val t = if (len2 > 0f) (((cx - a.x) * dx + (cy - a.y) * dy) / len2).coerceIn(0f, 1f) else 0f
                val d = length(cx - a.x - t * dx, cy - a.y - t * dy)
                if (d > r + 0.5f) continue
                val p = py * w + px
                val u = sign(dx * (cy - a.y) - dy * (cx - a.x)) * min(d / r, 1f)
                val c = (r + 0.5f - d).coerceIn(0f, 1f)
                if (stroke[p] == s && i - part[p] <= joint) {
                    // the same stretch: keep the value nearest to the centre line
                    if (abs(u) < abs(across[p])) across[p] = u
                    cover[p] = max(cover[p], c)
                } else {
                    across[p] = u
                    cover[p] = c
                }
                stroke[p] = s
                part[p] = i
                along[p] = done + t * len
            }
            done += len
        }
        return s
    }

    private fun sample(path: Path, step: Float): List<List<Point>> {
        val lines = ArrayList<List<Point>>()
        val m = PathMeasure(path, false)
        try {
            do {
                val length = m.length
                if (length <= 0f) continue
                val n = max(1, ceil(length / step).toInt())
                lines += (0..n).mapNotNull { m.getPosition(it * length / n) }
            } while (m.nextContour())
        } finally {
            m.close()
        }
        return lines
    }
}
