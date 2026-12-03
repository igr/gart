package dev.oblac.gart.pixels

import org.jetbrains.skia.Point
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Calls [action] once for each pixel of a [w] x [h] grid that has its centre in the convex [polygon].
 * [action] gets the index of the pixel, `y * w + x`. The pixels come row by row from the top, and
 * from left to right in a row. Pixels outside the grid are skipped.
 *
 * Because the function is inline, a non-local return from [action] stops the walk.
 */
inline fun forEachPixelInConvexPolygon(polygon: List<Point>, w: Int, h: Int, action: (Int) -> Unit) {
    val y0 = max(0, ceil(polygon.minOf { it.y } - 0.5f).toInt())
    val y1 = min(h - 1, floor(polygon.maxOf { it.y } - 0.5f).toInt())
    for (y in y0..y1) {
        val yc = y + 0.5f
        var lo = Float.MAX_VALUE
        var hi = -Float.MAX_VALUE
        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[(i + 1) % polygon.size]
            if ((a.y <= yc && yc < b.y) || (b.y <= yc && yc < a.y)) {
                val x = a.x + (yc - a.y) * (b.x - a.x) / (b.y - a.y)
                lo = min(lo, x)
                hi = max(hi, x)
            }
        }
        if (lo > hi) continue
        val x0 = max(0, ceil(lo - 0.5f).toInt())
        val x1 = min(w - 1, floor(hi - 0.5f).toInt())
        for (x in x0..x1) action(y * w + x)
    }
}
