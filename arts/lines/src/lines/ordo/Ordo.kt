package lines.ordo

import dev.oblac.gart.Gart
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Point

/*
 * ordo - a deck of threads. 2^k threads hang side by side in four blocks, one colour a block.
 * every band is one perfect riffle shuffle: cut the deck in two, then take one thread from
 * each half in turn. two shuffles mix the four blocks into the finest stripes. every shuffle
 * after that doubles the stripes, and after k shuffles each thread is home.
 */
private const val W = 1024
private const val H = 1024
private val OUT = ps("out", "ordo")
private val SS = pi("ss", 3, 1..4)

private val K = pi("k", 8, 2..10) // 2^k threads and k bands. at 5 I can follow every thread, 9 is a fog

private const val MARGIN = 70f
private const val FAT = 0.35f
private const val REST = 0.05f

private val PAL = Palettes.coolPalette(1)
private val GROUND = PAL.darkest()
private val INKS = PAL.pick(1, 4, 6, 9) // teal, cream, orange, rust

private val COUNT = 1 shl K
private val PITCH = (W - 2 * MARGIN) / (COUNT - 1f)
private val BAND = (H - 2 * MARGIN) / K

private fun shuffled(slot: Int) = if (slot == COUNT - 1) slot else 2 * slot % (COUNT - 1)

private fun thread(start: Int): Path {
    fun at(slot: Int, y: Float) = Point(MARGIN + PITCH * slot, y)
    val path = PathBuilder().moveTo(at(start, MARGIN))
    var slot = start
    repeat(K) { band ->
        val top = MARGIN + BAND * band
        val y0 = top + BAND * REST / 2
        val y1 = top + BAND * (1 - REST / 2)
        val mid = (y0 + y1) / 2
        val next = shuffled(slot)
        path.lineTo(at(slot, y0))
        path.cubicTo(at(slot, mid), at(next, mid), at(next, y1))
        path.lineTo(at(next, top + BAND))
        slot = next
    }
    return path.detach()
}

fun main(args: Array<String>) {
    val gart = Gart.of("ordo", W, H)

    val big = gart.supersampled(SS)
    val c = big.canvas
    c.clear(GROUND)
    c.scale(SS.toFloat(), SS.toFloat())

    // block by block, so a later block lies over the ones before it
    val inks = INKS.map { strokeOf(it, FAT * PITCH).apply { strokeCap = PaintStrokeCap.ROUND } }
    for (i in 0 until COUNT) c.drawPath(thread(i), inks[i * inks.size / COUNT])

    val g = big.downsample(SS)
    gart.saveImage(g, OUT.ensureExtension())
    println("ordo: $COUNT threads, $K shuffles")
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
