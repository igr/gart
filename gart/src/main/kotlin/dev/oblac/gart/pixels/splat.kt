package dev.oblac.gart.pixels

import dev.oblac.gart.math.mix
import org.jetbrains.skia.Point
import kotlin.math.floor

/**
 * Adds [v] to the float field [buf] (rows of [w]) at the point ([x], [y]), shared bilinearly over the
 * four nearest cells. This is the reverse of a bilinear sample: a point on a whole pixel goes all to
 * that pixel. A share that falls off the field is dropped. A NaN point adds nothing.
 */
fun splat(buf: FloatArray, w: Int, x: Float, y: Float, v: Float) {
    val h = buf.size / w
    if (!(x > -1f && y > -1f && x < w && y < h)) return
    val ix = floor(x).toInt()
    val iy = floor(y).toInt()
    val fx = x - ix
    val fy = y - iy
    addAt(buf, w, h, ix, iy, v * (1f - fx) * (1f - fy))
    addAt(buf, w, h, ix + 1, iy, v * fx * (1f - fy))
    addAt(buf, w, h, ix, iy + 1, v * (1f - fx) * fy)
    addAt(buf, w, h, ix + 1, iy + 1, v * fx * fy)
}

/** [splat] for a [Point]. */
fun splat(buf: FloatArray, w: Int, p: Point, v: Float) = splat(buf, w, p.x, p.y, v)

/**
 * Reads the float field [buf] (rows of [w]) at the point ([x], [y]), mixed bilinearly from the four
 * nearest cells. It has the same grid as [splat]: a point on a whole pixel gives exactly that pixel.
 * A point off the field reads the nearest edge. A NaN point gives NaN.
 */
fun sampleField(buf: FloatArray, w: Int, x: Float, y: Float): Float {
    val h = buf.size / w
    val cx = x.coerceIn(0f, w - 1f)
    val cy = y.coerceIn(0f, h - 1f)
    val ix = cx.toInt()
    val iy = cy.toInt()
    val right = minOf(ix + 1, w - 1)
    val below = minOf(iy + 1, h - 1) * w
    val top = mix(buf[iy * w + ix], buf[iy * w + right], cx - ix)
    val bottom = mix(buf[below + ix], buf[below + right], cx - ix)
    return mix(top, bottom, cy - iy)
}

/** [sampleField] at a [Point]. */
fun sampleField(buf: FloatArray, w: Int, p: Point): Float = sampleField(buf, w, p.x, p.y)

private fun addAt(buf: FloatArray, w: Int, h: Int, x: Int, y: Int, v: Float) {
    if (x in 0 until w && y in 0 until h) buf[y * w + x] += v
}
