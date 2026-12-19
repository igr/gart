package dev.oblac.gart.pixels

import dev.oblac.gart.gfx.toClosedPath
import dev.oblac.gart.gfx.toPath
import org.jetbrains.skia.Path
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect

/**
 * One line from [contours]: its [points] in order. The high side is on the right of the way it
 * runs, as seen on the screen. When it is [closed], the last point joins the first one, which is
 * not repeated.
 */
class ContourLine internal constructor(val points: List<Point>, val closed: Boolean) {
    fun toPath(): Path = if (closed) points.toClosedPath() else points.toPath()
}

/**
 * The contour lines of a grid of values at one [level], like the lines of equal height on a map.
 * [field] has [w] samples in a row, `field[y * w + x]`, as in [sampleField].
 *
 * A line runs where the field is [level] between two samples (marching squares), so it is much
 * smoother than the grid and stays sharp at any size. The lines are complete: one ends only at the
 * edge of the field or at a NaN. Equal input gives the same lines in the same order.
 *
 * - [area] is where the field lies on the page. The first sample is at its top left corner, the
 *   last one at its bottom right. Without it a point is in samples.
 * - [close] shuts the lines along the edge of the field, round the high side. Use it to fill or
 *   to hatch: the path of all lines together, even-odd, is the part that is at [level] or higher.
 *
 * Noise from pixel to pixel gives each speck its own ring. Blur such a field first.
 */
fun contours(
    field: FloatArray,
    w: Int,
    level: Float,
    area: Rect = Rect.makeWH(w - 1f, field.size / maxOf(w, 1) - 1f),
    close: Boolean = false,
): List<ContourLine> {
    require(w > 0 && field.size % w == 0) { "a field of ${field.size} samples has no rows of $w" }
    require(level.isFinite()) { "level must be a number, got $level" }
    val h = field.size / w
    val rim = if (close) 1 else 0
    val cols = w + 2 * rim
    val rows = h + 2 * rim
    // closed, there is one more sample all round, as low as it can be. that pulls the line onto the edge
    val grid = if (!close) field else FloatArray(cols * rows) { i ->
        val x = i % cols - 1
        val y = i / cols - 1
        if (x in 0 until w && y in 0 until h) field[y * w + x] else Float.NEGATIVE_INFINITY
    }

    // a line crosses the sides of the cells, and each side has a number: 2i goes right from sample i,
    // 2i + 1 goes down from it. in a cell a line comes in over one side and leaves over another, always
    // with the high samples on its right. so a side has at most one side after it, and a line is a walk
    // along [after]. nothing has to look for the nearest end
    val after = IntArray(2 * grid.size) { -1 }
    val entered = BooleanArray(2 * grid.size)
    fun link(from: Int, to: Int) {
        after[from] = to
        entered[to] = true
    }
    for (y in 0 until rows - 1) for (x in 0 until cols - 1) {
        val i = y * cols + x
        val tl = grid[i]
        val tr = grid[i + 1]
        val bl = grid[i + cols]
        val br = grid[i + cols + 1]
        if (tl.isNaN() || tr.isNaN() || bl.isNaN() || br.isNaN()) continue
        val top = 2 * i
        val left = 2 * i + 1
        val right = 2 * (i + 1) + 1
        val bottom = 2 * (i + cols)
        when ((if (tl >= level) 8 else 0) + (if (tr >= level) 4 else 0) + (if (br >= level) 2 else 0) + (if (bl >= level) 1 else 0)) {
            1 -> link(left, bottom)
            2 -> link(bottom, right)
            3 -> link(left, right)
            4 -> link(right, top)
            6 -> link(bottom, top)
            7 -> link(left, top)
            8 -> link(top, left)
            9 -> link(top, bottom)
            11 -> link(top, right)
            12 -> link(right, left)
            13 -> link(right, bottom)
            14 -> link(bottom, left)
            // the high ones face each other across the cell. the mean says if they join in the middle
            5 -> if ((tl + tr + bl + br) / 4 >= level) {
                link(left, top)
                link(right, bottom)
            } else {
                link(left, bottom)
                link(right, top)
            }
            10 -> if ((tl + tr + bl + br) / 4 >= level) {
                link(top, right)
                link(bottom, left)
            } else {
                link(top, left)
                link(bottom, right)
            }
        }
    }

    val sx = if (w > 1) area.width / (w - 1) else 0f
    val sy = if (h > 1) area.height / (h - 1) else 0f
    fun crossing(side: Int): Point {
        val i = side / 2
        val across = side % 2 == 0
        val a = grid[i]
        val b = grid[if (across) i + 1 else i + cols]
        val high = maxOf(a, b)
        val low = minOf(a, b)
        // from the high sample down, so the low rim of [close] gives exactly 0
        val down = when {
            high < Float.POSITIVE_INFINITY -> (level - high) / (low - high)
            low > Float.NEGATIVE_INFINITY -> 1f
            else -> 0.5f
        }
        val t = if (a == high) down else 1f - down
        val x = i % cols - rim + if (across) t else 0f
        val y = i / cols - rim + if (across) 0f else t
        return Point(area.left + x * sx, area.top + y * sy)
    }

    val lines = mutableListOf<ContourLine>()
    fun walk(start: Int) {
        val points = mutableListOf<Point>()
        var side = start
        var closed = false
        while (true) {
            // a sample right on the level gives the same point from more than one side
            crossing(side).let { if (points.isEmpty() || it != points.last()) points += it }
            val next = after[side]
            after[side] = -1
            closed = next == start
            if (next == -1 || closed) break
            side = next
        }
        if (closed && points.size > 1 && points.first() == points.last()) points.removeLast()
        if (points.size >= if (closed) 3 else 2) lines += ContourLine(points, closed)
    }
    for (side in after.indices) if (after[side] >= 0 && !entered[side]) walk(side) // from edge to edge
    for (side in after.indices) if (after[side] >= 0) walk(side)                   // loops
    return lines
}
