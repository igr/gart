package dev.oblac.gart.brush

import dev.oblac.gart.color.alphaf
import dev.oblac.gart.gfx.Line
import dev.oblac.gart.gfx.paint
import dev.oblac.gart.gfx.pathOf
import dev.oblac.gart.gfx.toClosedPath
import dev.oblac.gart.math.lerp
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.length
import dev.oblac.gart.math.rndGaussian
import dev.oblac.gart.math.rndf
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathMeasure
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// a step never goes under this whatever spacing × size comes to, so a tiny size cant spin
// millions of stamps
private const val MIN_STEP = 0.05f

// a dot never renders smaller than this. the stock brushes put down 0.2-0.3 px dots at size 1
// and antialiasing washes those out to nothing. the inflated dot keeps its alpha in proportion
// to the diameter (not the area): a hairline at size 1 stays a visible line, a spray stays a mist
private const val MIN_DOT = 1f

/**
 * Strokes [path] with [brush]: walks every contour and stamps the brush tip along it.
 *
 * @param color    ARGB ink; its alpha multiplies the brush opacity
 * @param size     uniform zoom of the brush (weight, scatter and spacing all scale with it)
 * @param rnd      source of every random decision; pass a seeded one for a repeatable render
 * @param wobble   optional field bending the stroke off the path, see [Wobble]
 * @param pressure optional extra pressure over `t` in 0..1 along each contour, multiplied into the brush's own
 * @param blend    how stamps land on what is there already; MULTIPLY reads well for dry media on paper
 */
fun Canvas.drawBrush(
    path: Path,
    brush: Brush,
    color: Int,
    size: Float = 1f,
    rnd: Random = Random.Default,
    wobble: Wobble? = null,
    pressure: ((t: Float) -> Float)? = null,
    blend: BlendMode = BlendMode.SRC_OVER,
) {
    require(size > 0f) { "size must be > 0" }
    BrushStroker(this, brush, color, size, rnd, wobble, pressure, blend).stroke(path)
}

/** Strokes the polyline through [points]; fewer than two points draws nothing. */
fun Canvas.drawBrush(
    points: List<Point>,
    brush: Brush,
    color: Int,
    size: Float = 1f,
    rnd: Random = Random.Default,
    wobble: Wobble? = null,
    pressure: ((t: Float) -> Float)? = null,
    blend: BlendMode = BlendMode.SRC_OVER,
) {
    if (points.size < 2) return
    pathOf(points).use { drawBrush(it, brush, color, size, rnd, wobble, pressure, blend) }
}

fun Canvas.drawBrush(
    line: Line,
    brush: Brush,
    color: Int,
    size: Float = 1f,
    rnd: Random = Random.Default,
    wobble: Wobble? = null,
    pressure: ((t: Float) -> Float)? = null,
    blend: BlendMode = BlendMode.SRC_OVER,
) = drawBrush(line.a, line.b, brush, color, size, rnd, wobble, pressure, blend)

fun Canvas.drawBrush(
    a: Point,
    b: Point,
    brush: Brush,
    color: Int,
    size: Float = 1f,
    rnd: Random = Random.Default,
    wobble: Wobble? = null,
    pressure: ((t: Float) -> Float)? = null,
    blend: BlendMode = BlendMode.SRC_OVER,
) {
    pathOf(a, b).use { drawBrush(it, brush, color, size, rnd, wobble, pressure, blend) }
}

/**
 * A brush that makes one stamp at each point where you put it down. This brush is for marks
 * that have no path: a stipple, a scatter, or the landings of an iterated map. One dab is one
 * step of [drawBrush] with the same brush. Thus dabs and strokes look the same on the page.
 *
 * [pressure] has the same effect as the pressure profile of a stroke. It scales the dot
 * (squared), the alpha, and the wander. [angle] is the direction in which the hand moves, in
 * radians. The scatter is wider across this direction than along it. Image tips and custom
 * tips turn to this direction.
 *
 * One dabber is for one run of marks. The dabber holds the paint. It sets the opacity of the
 * run once, as a stroke does. Thus all dabs of one run are lighter or darker together.
 */
class BrushDabber(
    c: Canvas,
    brush: Brush,
    color: Int,
    size: Float = 1f,
    rnd: Random = Random.Default,
    blend: BlendMode = BlendMode.SRC_OVER,
) {
    init {
        require(size > 0f) { "size must be > 0" }
    }

    private val stamper = Stamper(c, brush, color, size, rnd, blend)
    private val opacity = stamper.rollOpacity()

    fun dab(x: Float, y: Float, pressure: Float = 1f, angle: Float = 0f) {
        if (pressure <= 0f) return
        stamper.stamp(x, y, cos(angle), sin(angle), pressure, opacity, step = 0f)
    }
}

/**
 * The walker for one stroke. It steps along each contour of the path. At each step it
 * calculates the pressure and gives the point to the [Stamper].
 */
private class BrushStroker(
    c: Canvas,
    private val brush: Brush,
    color: Int,
    private val size: Float,
    private val rnd: Random,
    private val wobble: Wobble?,
    private val modulate: ((Float) -> Float)?,
    blend: BlendMode,
) {
    private val stamper = Stamper(c, brush, color, size, rnd, blend)

    fun stroke(path: Path) {
        val m = PathMeasure(path, false)
        stamper.open(path.bounds)
        try {
            do contour(m) while (m.nextContour())
        } finally {
            stamper.close()
            m.close()
        }
    }

    private fun contour(m: PathMeasure) {
        val length = m.length
        if (length <= 0f) return
        val step = max(brush.spacing * size, MIN_STEP)
        val steps = max(1, (length / step).roundToInt())
        val pressureAt = brush.pressure.along(rnd, length)
        val opacity = stamper.rollOpacity()
        stamper.land()
        var offX = 0f
        var offY = 0f
        for (i in 0 until steps) {
            val s = i * step
            val pos = m.getPosition(s) ?: break
            val tan = m.getTangent(s)
            var tx = tan?.x ?: 1f
            var ty = tan?.y ?: 0f
            val tl = length(tx, ty)
            if (tl < 1e-6f) {
                tx = 1f; ty = 0f
            } else {
                tx /= tl; ty /= tl
            }
            // where the hand is: on the path, plus whatever the wobble has drifted it so far
            val x = pos.x + offX
            val y = pos.y + offY
            var dx = tx
            var dy = ty
            if (wobble != null) {
                val a = wobble.at(x, y)
                val ca = cos(a)
                val sa = sin(a)
                dx = tx * ca - ty * sa
                dy = tx * sa + ty * ca
                offX += step * (dx - tx)
                offY += step * (dy - ty)
            }
            var p = pressureAt(s)
            if (modulate != null) p *= modulate(s / length)
            if (p <= 0f) continue
            stamper.stamp(x, y, dx, dy, p, opacity, step)
        }
    }
}

/**
 * The paint, the ink, and the stamp procedure for each tip. Strokes and dabs use the same
 * stamper.
 */
private class Stamper(
    private val c: Canvas,
    private val brush: Brush,
    color: Int,
    private val size: Float,
    private val rnd: Random,
    blend: BlendMode,
) {
    private val rgb = color and 0xFFFFFF
    private val inkAlpha = alphaf(color)
    private val paint = paint().apply {
        blendMode = blend
    }

    // image tips: the image is only a shape. SRC_IN swaps its colour for the ink, keeps its alpha
    private val imagePaint = (brush.tip as? Tip.Image)?.let {
        paint().apply {
            blendMode = blend
            colorFilter = ColorFilter.makeBlend(rgb or (0xFF shl 24), BlendMode.SRC_IN)
        }
    }

    // a merged nib: the stamps of one stroke add up in a layer of their own. PLUS makes two stamps
    // that touch join with no seam. the layer holds alpha only (a sum of ink colour would go past
    // the ink and turn white), it gets the ink when it lands on the page with the blend of the brush
    private val merging = (brush.tip as? Tip.Nib)?.merge == true
    private val sumPaint = paint().apply { blendMode = BlendMode.PLUS }
    private val layerPaint = paint().apply {
        blendMode = blend
        colorFilter = ColorFilter.makeBlend(rgb or (0xFF shl 24), BlendMode.SRC_IN)
    }

    fun open(bounds: Rect) {
        if (merging) c.saveLayer(bounds.inflate(brush.weight * size * 2f), layerPaint)
    }

    fun close() {
        if (merging) c.restore()
    }

    // the whole stroke (or run of dabs) a touch lighter or darker than the one before
    fun rollOpacity(): Float = (brush.opacity * (1f + rnd.rndGaussian(0f, 0.03f))).coerceIn(0f, 1f)

    // step is the distance to the next stamp of the stroke, 0 for a lone dab
    fun stamp(x: Float, y: Float, dx: Float, dy: Float, p: Float, opacity: Float, step: Float) {
        when (val tip = brush.tip) {
            Tip.Dots -> dots(x, y, dx, dy, p, opacity)
            is Tip.Spray -> spray(tip, x, y, p, opacity)
            Tip.Marker -> marker(x, y, p, opacity)
            is Tip.Image -> image(tip, x, y, dx, dy, p, opacity)
            is Tip.Custom -> custom(tip, x, y, dx, dy, p, opacity)
            is Tip.Nib -> nib(tip, x, y, dx, dy, p, opacity, step)
        }
    }

    // ---- the tips ----

    private fun dots(x: Float, y: Float, dx: Float, dy: Float, p: Float, opacity: Float) {
        if (rnd.nextFloat() >= brush.grain * p) return
        // how far this dot may wander. sharp brushes keep it even, soft ones let it spike,
        // and a light touch spikes more
        val vib = size * brush.scatter * (brush.sharpness + (1f - brush.sharpness) * rnd.rndGaussian() / p)
        val perp = vib * rnd.rndf(-1f, 1f)
        val along = 0.3f * vib * rnd.rndf(-1f, 1f)
        val cx = x - dy * perp + dx * along
        val cy = y + dx * perp + dy * along
        val d = p * p * brush.weight * size * rnd.rndf(0.85f, 1.15f)
        val a = max(0.9f, p) * opacity * rnd.rndf(0.75f, 1.1f)
        dot(cx, cy, d, a)
    }

    private fun spray(tip: Tip.Spray, x: Float, y: Float, p: Float, opacity: Float) {
        val r = size * brush.scatter * p + size * brush.scatter * rnd.rndGaussian() / 3f
        val sw = brush.weight * size * rnd.rndf(0.9f, 1.1f)
        val n = min(ceil(tip.specks / p).toInt(), tip.specks * 4)
        repeat(n) {
            val rr = r * rnd.rndf(0.9f, 1.1f)
            val rx = rr * rnd.rndf(-1f, 1f)
            val ry = rnd.rndf(-1f, 1f) * sqrt(max(0f, rr * rr - rx * rx))
            dot(x + rx, y + ry, sw, opacity)
        }
    }

    private fun marker(x: Float, y: Float, p: Float, opacity: Float) {
        val vib = size * brush.scatter
        val cx = x + vib * rnd.rndf(-1f, 1f)
        val cy = y + vib * rnd.rndf(-1f, 1f)
        dot(cx, cy, size * brush.weight * p, opacity * max(0.8f, p) * rnd.rndf(0.9f, 1.1f))
    }

    private fun image(tip: Tip.Image, x: Float, y: Float, dx: Float, dy: Float, p: Float, opacity: Float) {
        val vib = size * brush.scatter
        val cx = x + vib * rnd.rndf(-1f, 1f)
        val cy = y + vib * rnd.rndf(-1f, 1f)
        val ext = brush.weight * size * p
        val angle = rotation(tip.rotate, dx, dy)
        val a = opacity * max(0.8f, p) * rnd.rndf(0.9f, 1.1f)
        val ip = imagePaint!!
        ip.alpha = (a.coerceIn(0f, 1f) * inkAlpha * 255f + 0.5f).toInt()
        val img = tip.image
        val scale = ext / max(img.width, img.height)
        val hw = img.width * scale / 2f
        val hh = img.height * scale / 2f
        c.save()
        c.translate(cx, cy)
        c.rotate(Math.toDegrees(angle.toDouble()).toFloat())
        c.drawImageRect(
            img,
            Rect(0f, 0f, img.width.toFloat(), img.height.toFloat()),
            Rect(-hw, -hh, hw, hh),
            SamplingMode.LINEAR,
            ip,
            true,
        )
        c.restore()
    }

    private fun custom(tip: Tip.Custom, x: Float, y: Float, dx: Float, dy: Float, p: Float, opacity: Float) {
        val vib = size * brush.scatter
        val cx = x + vib * rnd.rndf(-1f, 1f)
        val cy = y + vib * rnd.rndf(-1f, 1f)
        val ext = brush.weight * size * p
        val angle = rotation(tip.rotate, dx, dy)
        val a = opacity * max(0.8f, p) * rnd.rndf(0.9f, 1.1f)
        paint.color = withAlpha(a)
        c.save()
        c.translate(cx, cy)
        c.rotate(Math.toDegrees(angle.toDouble()).toFloat())
        c.scale(ext, ext)
        tip.draw(c, paint)
        c.restore()
    }

    private fun nib(tip: Tip.Nib, x: Float, y: Float, dx: Float, dy: Float, p: Float, opacity: Float, step: Float) {
        val vib = size * brush.scatter
        val cx = x + vib * rnd.rndf(-1f, 1f)
        val cy = y + vib * rnd.rndf(-1f, 1f)
        val ext = brush.weight * size * p
        val jitter = rnd.rndf(0.9f, 1.1f)
        val a = opacity * max(0.8f, p)
        if (merging && step > 0f) {
            joinedNib(tip, cx, cy, dx, dy, ext, tip.hair * size * p, a, step)
            return
        }
        val half = tip.hair / brush.weight / 2f // in units of the bar length
        paint.color = withAlpha(a * jitter)
        c.save()
        c.translate(cx, cy)
        c.scale(ext, ext)
        c.rotate(-tip.angle)
        c.drawRect(Rect.makeLTRB(-0.5f, -half, 0.5f, half), paint)
        c.restore()
    }

    // the corners of the bar at the stamp before this one, null when the nib has just landed
    private var barBefore: List<Point>? = null

    fun land() {
        barBefore = null
    }

    // the band from the bar before to this bar, so two stamps share an edge and the side of the
    // stroke is one line. no jitter: on a page this big it would show as a stripe per stamp
    private fun joinedNib(tip: Tip.Nib, cx: Float, cy: Float, dx: Float, dy: Float, long: Float, thick: Float, a: Float, step: Float) {
        val rad = Math.toRadians(tip.angle.toDouble())
        val u = Vec2(cos(rad).toFloat(), -sin(rad).toFloat()) // along the bar
        val n = u.perpendicular() // across it
        val before = barBefore

        // how many stamps lie on one spot. under 1 they leave a comb, under 2 stripes, and the
        // band gets the mean tone of those
        // (at the landing there is no bar before, so the step says where the next one will be)
        val pitch = if (before == null) step * abs(dx * n.x + dy * n.y)
        else abs((cx - (before[0].x + before[2].x) / 2f) * n.x + (cy - (before[0].y + before[2].y) / 2f) * n.y)
        val layers = if (pitch > 0f) thick / pitch else Float.MAX_VALUE
        val twice = 1f - (1f - a) * (1f - a)
        val tone = if (layers < 1f) a * layers else lerp(a, twice, (layers - 1f).coerceAtMost(1f))

        // a thick bar under a band of that tone would show again as stripes, so the bar is a line
        // up to 2 layers. past that all is solid and it grows to its own thickness, which is what
        // is left of the stroke where it runs along the nib
        val l = long / 2f
        val h = thick / 2f * (layers - 2f).coerceIn(0f, 1f)
        val bar = listOf(
            Point(cx + u.x * l + n.x * h, cy + u.y * l + n.y * h),
            Point(cx - u.x * l + n.x * h, cy - u.y * l + n.y * h),
            Point(cx - u.x * l - n.x * h, cy - u.y * l - n.y * h),
            Point(cx + u.x * l - n.x * h, cy + u.y * l - n.y * h),
        )
        barBefore = bar
        sumPaint.color = (tone.coerceIn(0f, 1f) * inkAlpha * 255f + 0.5f).toInt() shl 24
        convexHull(if (before == null) bar else before + bar).toClosedPath().use { c.drawPath(it, sumPaint) }
    }

    private fun rotation(rotate: Rotate, dx: Float, dy: Float): Float = when (rotate) {
        Rotate.NONE -> 0f
        Rotate.NATURAL -> atan2(dy, dx)
        Rotate.RANDOM -> rnd.rndf(0f, TAUf)
    }

    private fun dot(cx: Float, cy: Float, d: Float, a: Float) {
        if (d <= 0f || a <= 0f) return
        if (d < MIN_DOT) {
            paint.color = withAlpha(a * d / MIN_DOT)
            c.drawCircle(cx, cy, MIN_DOT / 2f, paint)
        } else {
            paint.color = withAlpha(a)
            c.drawCircle(cx, cy, d / 2f, paint)
        }
    }

    private fun withAlpha(a: Float): Int =
        ((a.coerceIn(0f, 1f) * inkAlpha * 255f + 0.5f).toInt() shl 24) or rgb
}

// monotone chain, counter-clockwise, no point twice
private fun convexHull(points: List<Point>): List<Point> {
    val sorted = points.sortedWith(compareBy<Point> { it.x }.thenBy { it.y })
    fun turn(o: Point, a: Point, b: Point) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    fun half(run: List<Point>): List<Point> {
        val out = ArrayList<Point>()
        for (p in run) {
            while (out.size >= 2 && turn(out[out.size - 2], out[out.size - 1], p) <= 0f) out.removeAt(out.size - 1)
            out += p
        }
        return out.dropLast(1)
    }
    return half(sorted) + half(sorted.reversed())
}
