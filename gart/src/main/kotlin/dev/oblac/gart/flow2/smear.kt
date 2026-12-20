package dev.oblac.gart.flow2

import dev.oblac.gart.Dimension
import dev.oblac.gart.math.hash01
import dev.oblac.gart.pixels.sampleField
import dev.oblac.gart.util.parallelForRows
import dev.oblac.gart.vector.MutableVec2
import org.jetbrains.skia.Rect
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Noise smeared along this field, so the flow shows as a grain like silk or brushed metal (line
 * integral convolution). One value per pixel of [d], rows of `d.w`, in 0..1 with 0.5 as the
 * middle grey.
 *
 * For each pixel it walks [reach] px with the flow and as far against it, and takes the mean of
 * the noise on the way. Pixels along the flow share most of their way and look alike, pixels
 * across it do not, and that makes the streaks. The mean of much noise is nearly flat grey, so
 * the result is stretched back to a full contrast.
 *
 * - [seed] picks the noise. The noise is fixed to the page, not to its size.
 * - [reach] is half the length of a streak. Long ones are silk, short ones felt.
 * - [grain] is the size of a speck of the noise, so also the width of a streak. From about 5 px
 *   the streaks become bands, like ink in water.
 * - [step] is the length of one step. Keep it well under the size of the smallest whirl.
 *
 * For the same picture on a bigger page, scale the field, [reach], [grain] and [step] with it.
 * It then takes as many steps per pixel as before.
 *
 * The field is read from several threads, and up to [reach] px off the page. [bake] a slow field
 * first, with [reach] as the margin.
 */
fun VectorField.smear(d: Dimension, seed: Int, reach: Float, grain: Float = 1f, step: Float = 1f): FloatArray {
    require(grain > 0f) { "grain must be positive, got $grain" }
    requireSteps(reach, step)
    // the walks leave the page, so the noise has to go on round it. a cell is hashed from its place,
    // so it is the same one whatever the reach and the page are
    val first = floor(-reach / grain).toInt() - 1
    val cols = ceil((d.w + reach) / grain).toInt() + 2 - first
    val rows = ceil((d.h + reach) / grain).toInt() + 2 - first
    val noise = FloatArray(cols * rows) { hash01(it % cols + first, it / cols + first, seed) }

    val res = walkAll(d.w, d.h, reach, step, null) { x, y -> sampleField(noise, cols, x / grain - first, y / grain - first) }
    val mean = res.average()
    val dev = sqrt(res.sumOf { (it - mean) * (it - mean) } / res.size).coerceAtLeast(1e-9)
    for (i in res.indices) res[i] = (0.5 + CONTRAST * (res[i] - mean) / dev).toFloat().coerceIn(0f, 1f)
    return res
}

/**
 * Smears [field] along this flow: each value becomes the mean of the values [reach] px with the
 * flow and as far against it, near ones counting more. [field] has rows of [w], one value per
 * pixel, as in [sampleField]: a trail of physarum, the tones of a picture.
 *
 * The values keep their scale. A walk ends at the edge of [field] and where the flow has no
 * direction, and a NaN on the way is left out. [step] is as in the other [smear].
 */
fun VectorField.smear(field: FloatArray, w: Int, reach: Float, step: Float = 1f): FloatArray {
    require(w > 0 && field.size % w == 0) { "a field of ${field.size} values has no rows of $w" }
    requireSteps(reach, step)
    val h = field.size / w
    return walkAll(w, h, reach, step, Rect.makeWH(w - 1f, h - 1f)) { x, y -> sampleField(field, w, x, y) }
}

// by eye: two thirds of the pixels stay between 0.28 and 0.72, and about one in forty goes to pure black or white
private const val CONTRAST = 0.22

private fun requireSteps(reach: Float, step: Float) {
    require(step > 0f) { "step must be positive, got $step" }
    require(reach >= step && reach.isFinite()) { "reach must be at least one step ($step), got $reach" }
}

private class Mean {
    private var sum = 0f
    private var weight = 0f

    fun clear() {
        sum = 0f
        weight = 0f
    }

    fun add(value: Float, share: Float) {
        if (value.isNaN()) return
        sum += value * share
        weight += share
    }

    fun value() = sum / weight
}

private inline fun VectorField.walkAll(
    w: Int,
    h: Int,
    reach: Float,
    step: Float,
    bounds: Rect?,
    crossinline read: (x: Float, y: Float) -> Float,
): FloatArray {
    val res = FloatArray(w * h)
    val steps = (reach / step).roundToInt()
    parallelForRows(h) { y0, y1 ->
        val v = MutableVec2()
        val p = MutableVec2()
        val mean = Mean()
        for (py in y0 until y1) for (px in 0 until w) {
            mean.clear()
            mean.add(read(px.toFloat(), py.toFloat()), 1f)
            for (way in 0..1) {
                p.set(px.toFloat(), py.toFloat())
                for (i in 1..steps) {
                    if (!advance(p.x, p.y, if (way == 0) step else -step, Integrator.RK2, v, p)) break
                    if (bounds != null && (p.x < bounds.left || p.y < bounds.top || p.x > bounds.right || p.y > bounds.bottom)) break
                    // the far ends count less and less, so a streak fades out and does not just stop
                    mean.add(read(p.x, p.y), 1f - i / (steps + 1f))
                }
            }
            res[py * w + px] = mean.value()
        }
    }
    return res
}
