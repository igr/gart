package pixelmania.tower

import dev.oblac.gart.Gart
import dev.oblac.gart.gfx.drawImage
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.smoothstep
import org.jetbrains.skia.Point
import kotlin.math.min
import kotlin.math.sin

private val SIZE = pi("size", 1024, 256..16384)
private val SEED = pi("seed", 1)
private val OUT = ps("out", "tower05")

private val SLICES = pi("slices", 8, 1..GRAINS)
private val FALL = pf("fall", 560f)
private val SLANT = pf("slant", 260f)
private val LOOSE = pf("loose", 60f)
private val WAVE = pf("wave", 1.7f)

private val WIDE = pf("wide", 300f)
private val THIN = pf("thin", 176f)
private val SOFT = pf("soft", 1f, .01f..10f)
private val FROM = pf("from", .5f, 0f..1f)
private val FADE = pf("fade", 260f, 0f..4000f)

private fun light(at: Point): Float {
    val place = at.x * SLICES / GRAINS
    val slice = place.toInt()
    val across = place - slice
    val along = slice / SLICES.toFloat()

    val top = 90 + FALL * along + LOOSE * sin(slice * WAVE) + SLANT * across
    val tall = (WIDE - THIN * along).coerceAtLeast(0f)
    val start = top + tall * FROM
    val end = top + tall + FADE * across

    val upper = smoothstep(-.5f, .5f, (at.y - top) / (6 + 90 * across) / SOFT)
    val lower = (end - at.y) / (end - start)
    return min(upper, lower).coerceAtLeast(0f)
}

fun main(args: Array<String>) {
    val gart = Gart.of("tower05", SIZE, SIZE)
    println(gart)

    val g = gart.gartvas()
    val c = g.canvas
    c.scale(SIZE / GRAINS.toFloat(), SIZE / GRAINS.toFloat())
    c.drawImage(grains(SEED) { at, _ -> .94f * light(at) }.image())

    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
