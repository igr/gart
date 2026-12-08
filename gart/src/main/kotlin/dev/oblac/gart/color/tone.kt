package dev.oblac.gart.color

import dev.oblac.gart.vector.Vec3
import kotlin.math.exp
import kotlin.math.pow

/**
 * Light to tone: `(1 - e^(-exposure l))^gamma`. Any light `l >= 0` maps into `0..1`.
 *
 * The exponential rolls bright light off toward white, so nothing clips. It works like film:
 * each extra unit of light exposes the same share of the film that is still clear. A gamma over 1
 * sinks the mid tones.
 */
class ToneCurve(val exposure: Float, val gamma: Float = 1f) {
    operator fun invoke(l: Float): Float = (1f - exp(-exposure * l)).pow(gamma)

    /**
     * The color of a [light] with linear r, g, b in `x`, `y`, `z`. Each channel goes through the
     * curve on its own, then they are packed with alpha 255. With a gamma of `1 / 2.2` this is
     * the way back from [linearOf].
     */
    fun rgb(light: Vec3): Int = rgb(level(light.x), level(light.y), level(light.z))

    private fun level(l: Float): Int = (this(l) * 255f + 0.5f).toInt().coerceIn(0, 255)
}

// one channel in linear light, gamma 2.2
private val LINEAR = FloatArray(256) { (it / 255f).pow(2.2f) }

/**
 * The r, g, b of a packed ARGB [color] in linear light (gamma 2.2), each in `0..1`.
 * Do light math on this: multiply by a light, add, mix. The alpha of [color] does not count.
 */
fun linearOf(color: Int): Vec3 = Vec3(LINEAR[red(color)], LINEAR[green(color)], LINEAR[blue(color)])

/**
 * Mixes two colors in linear light (gamma 2.2), the way printed dots mix from a step back.
 * Each channel goes to linear light with the power 2.2, mixes there, and goes back with the
 * power 1/2.2. A plain sRGB lerp like [lerpColor] sits too dark in the mid tones.
 * [t] clamps to `0..1`. The alpha of the two colors does not count, the result is opaque.
 */
fun lerpColorInLight(from: Int, to: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun ch(p: Int, q: Int) = ((LINEAR[p] + (LINEAR[q] - LINEAR[p]) * k).pow(1f / 2.2f) * 255f + 0.5f).toInt().coerceIn(0, 255)
    return rgb(ch(red(from), red(to)), ch(green(from), green(to)), ch(blue(from), blue(to)))
}

/**
 * Ink to paper in 256 steps of [lerpColorInLight].
 */
class InkRamp(ink: Int, paper: Int) {

    private val lut = IntArray(256) { lerpColorInLight(ink, paper, it / 255f) }

    /**
     * The color at [t]: 0 is the ink, 1 is the paper. Values outside `0..1` clamp.
     */
    fun at(t: Float): Int = lut[(t.coerceIn(0f, 1f) * 255f + 0.5f).toInt()]

    /**
     * Each channel goes through the ramp on its own, then they are packed with alpha 255.
     */
    fun rgb(r: Float, g: Float, b: Float): Int = rgb(red(at(r)), green(at(g)), blue(at(b)))
}
