package pixelmania.tower

import dev.oblac.gart.Gart
import dev.oblac.gart.gfx.drawImage
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.toRadians
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point

private val SIZE = pi("size", 1024, 256..16384)
private val SEED = pi("seed", 1)
private val OUT = ps("out", "tower04")

private val SLICES = pi("slices", 8, 2..GRAINS)
private val FROM = pf("from", 29f)
private val TO = pf("to", 149f)
private val FAR = pf("far", 300f, 0f..3000f)
private val LAMP = pf("lamp", 100f, 1f..400f)

private val MIDY = pf("midy", 400f)
private val WIDE = pf("wide", 128f, 1f..900f)
private val FOOT = pf("foot", .4f, 0f..1f)
private val TALL = pf("tall", .6f, 0f..5f)

private val middle = Point(GRAINS / 2f, MIDY)
private val tower = Tower(middle, WIDE, FOOT, TALL)

private val lamps = List(SLICES) {
    val angle = FROM + (TO - FROM) * it / (SLICES - 1)
    Lamp(middle.offset(Vec2.of(-angle.toRadians()) * FAR), LAMP)
}

fun main(args: Array<String>) {
    val gart = Gart.of("tower04", SIZE, SIZE)
    println(gart)

    val g = gart.gartvas()
    val c = g.canvas
    c.scale(SIZE / GRAINS.toFloat(), SIZE / GRAINS.toFloat())
    c.drawImage(grains(SEED) { at, rnd -> lamps[(at.x * SLICES / GRAINS).toInt()].shine(at, tower, rnd) }.image())

    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
