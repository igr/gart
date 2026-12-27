package dev.oblac.gart.fx

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.math.hash01
import dev.oblac.gart.math.seededRandom
import org.jetbrains.skia.Point
import kotlin.random.Random

/**
 * Adds fine monochrome film grain over the whole canvas, in place.
 *
 * Deterministic for a given [seed]: the default noise field is a pure hash of pixel coordinates,
 * so a seeded generative piece renders identically across runs. Pass [noise] to substitute a
 * different per-pixel field; it receives the pixel `(x, y)` and must return a value in `[0, 1)`.
 *
 * @param gartvas canvas to grain in place
 * @param amount  grain strength (`0f`..`1f`); mapped to a ±`amount * 40` luma jitter per channel
 * @param seed    seed for the default coordinate hash
 * @param noise   per-pixel noise source returning `[0, 1)`; defaults to a seeded coordinate hash
 */
fun addGrain(
    gartvas: Gartvas,
    amount: Float,
    seed: Int,
    noise: (x: Int, y: Int) -> Float = { x, y -> hash01(x, y + 1, seed) },
) {
    val m = Gartmap(gartvas)
    val px = m.pixels
    val amp = amount.coerceIn(0f, 1f) * 40f
    val w = gartvas.d.w
    for (i in px.indices) {
        val n = (noise(i % w, i / w) - 0.5f) * 2f * amp
        val col = px[i]
        val r = (((col ushr 16) and 0xFF) + n).toInt().coerceIn(0, 255)
        val gg = (((col ushr 8) and 0xFF) + n).toInt().coerceIn(0, 255)
        val b = ((col and 0xFF) + n).toInt().coerceIn(0, 255)
        px[i] = (0xFF shl 24) or (r shl 16) or (gg shl 8) or b
    }
    m.drawToCanvas(gartvas)
}

/**
 * Makes a black and white picture out of coin tosses. The grain is not a layer on the picture, it
 * is the picture.
 *
 * Each dot of [d] is tossed [tosses] times. A toss hits with the chance [dust] + [light], and the
 * share of the hits is the brightness of the dot. A light of 1 gives flat white. A light of 0 gives
 * black with a few specks, which come from the [dust].
 *
 * [light] runs once for each toss. It gets the middle of the dot and the random of the picture, so
 * it can draw a number of its own. A random spot on a lamp gives a soft shadow. A random moment of
 * a movement gives a soft edge.
 *
 * For a print, keep [d] and scale the image up on the canvas. The dots get bigger and the picture
 * stays the same.
 */
fun tossGrain(
    d: Dimension,
    seed: Int,
    tosses: Int = 4,
    dust: Float = 0.03f,
    light: (at: Point, rnd: Random) -> Float,
): Gartmap {
    val rnd = seededRandom(seed)
    val map = Gartmap(d)
    for (y in 0 until d.h) for (x in 0 until d.w) {
        val at = Point(x + 0.5f, y + 0.5f)
        // the toss draws before the light does. each finished piece depends on this order
        val hits = (1..tosses).count { rnd.nextFloat() < dust + light(at, rnd) }
        map[x, y] = lerpColor(BwColors.pureBlack, BwColors.pureWhite, hits / tosses.toFloat())
    }
    return map
}
