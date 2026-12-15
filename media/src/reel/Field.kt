package reel

import dev.oblac.gart.gfx.distanceTo
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.math.rndb
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

internal const val FRAME = 44f
internal const val PITCH = 30f    // px from one line to the next
internal const val WEIGHT = 3.2f
internal const val CLEAR = 30f    // nothing this near the words or the work
private const val FADE = 170f     // then this far till a line has its full length
private const val WIND = 1.1f     // turns of the wind across the page, as on the card
private const val SWAY = 0.30f    // how far the wind moves on in one reel
private const val SUN = 330f

/** How much of a small line is left next to something, its length and its weight. Both 0..1. */
class Room(val length: Float, val weight: Float) {
    // on = 0 is as if nothing is there
    fun at(on: Float) = Room(1f - on * (1f - length), 1f - on * (1f - weight))
    operator fun times(o: Room) = Room(length * o.length, weight * o.weight)
}

/** The small lines of the card. They lean with one slow wind and step back from what lies on the page. */
class Field(rng: Random) {
    private val off = rng.nextFloat() * 100f
    private val side = if (rng.rndb()) 0.78f else 0.22f  // the sun is in one of the top corners
    private val inkLine = strokeOf(ink, WEIGHT).apply { strokeCap = PaintStrokeCap.ROUND }
    private val rustLine = strokeOf(rust, WEIGHT).apply { strokeCap = PaintStrokeCap.ROUND }

    val marks: List<Point> = buildList {
        var row = 0
        var y = FRAME + PITCH / 2
        while (y < H - FRAME) {
            var x = FRAME + PITCH / 2 + if (row % 2 == 1) PITCH / 2 else 0f
            while (x < W - FRAME) {
                add(Point(x + rng.nextFloat() * PITCH * 0.2f, y + rng.nextFloat() * PITCH * 0.2f))
                x += PITCH
            }
            y += PITCH * 0.866f
            row++
        }
    }

    // half a line at full length. the wind walks a circle in the noise, so the last frame meets the first
    fun lean(p: Point, m: Moment): Vec2 {
        val w = TAUf * m.round
        val a = PIf * 1.3f * SimplexNoise.noise(p.x * WIND / W + off + SWAY * cos(w), p.y * WIND / W + SWAY * sin(w))
        return Vec2.of(a) * (PITCH * 0.4f)
    }

    private fun sun(m: Moment): Point {
        val w = TAUf * m.round
        return Point(W * (side + 0.10f * cos(w)), H * (0.15f + 0.05f * sin(w)))
    }

    fun room(things: List<Rect>): List<Room> = marks.map { p ->
        val far = things.minOf { distanceTo(it, p) }
        Room(smoothstep(CLEAR, CLEAR + FADE, far), smoothstep(CLEAR - 14f, CLEAR, far))
    }

    fun draw(c: Canvas, m: Moment, left: (Int) -> Room) {
        val sun = sun(m)
        marks.forEachIndexed { i, p ->
            val room = left(i)
            if (room.weight < 0.02f) return@forEachIndexed
            val hot = p.distanceTo(sun) < SUN
            val pen = if (hot) rustLine else inkLine
            pen.strokeWidth = WEIGHT * room.weight * if (hot) 1.25f else 1f
            val half = lean(p, m) * room.length
            c.drawLine(p.x - half.x, p.y - half.y, p.x + half.x, p.y + half.y, pen)
        }
    }
}

internal fun distanceTo(r: Rect, p: Point): Float =
    hypot(max(max(r.left - p.x, p.x - r.right), 0f), max(max(r.top - p.y, p.y - r.bottom), 0f))

// 0..1 between a and b, flat outside
internal fun ramp(a: Float, b: Float, x: Float) = ((x - a) / (b - a)).coerceIn(0f, 1f)

// softer than smoothstep at both ends
internal fun ease(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6 - 15) + 10)
}
