package pixelmania.tower

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.gfx.distSquaredToSegment
import dev.oblac.gart.gfx.drawImage
import dev.oblac.gart.gfx.lerp
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.gfx.plus
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.rndInDisc
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PAGE = 1024
private const val FADE = 825f
private const val GRAIN = .35f

private val SIZE = pi("size", 1024, 256..16384)
private val SEED = pi("seed", 1)
private val OUT = ps("out", "tower02")

private val HOURS = pi("hours", 8, 1..PAGE)
private val NOON = pf("noon", .33f, .05f..3f)
private val FOOT = pf("foot", .28f, 0f..3f)
private val WIDE = pf("wide", 140f, 10f..400f)
private val MIDX = pf("midx", .3f)
private val FAR = pf("far", 460f, 150f..4000f)
private val LAMP = pf("lamp", 38f, 1f..140f)
private val LIGHT = pf("light", 1.6f, .1f..9f)
private val LOOKS = pi("looks", 2, 1..64)

private val tower = Point(PAGE * MIDX, PAGE * .36f)

private class Hour(t: Float) {
    private val lamp = tower.offset(Vec2.of(-t) * FAR)
    private val foot = min(FOOT / sin(t), 1f)
    private val top = min(NOON / sin(t), 1f)

    fun shine(at: Point, rnd: Random): Float {
        val spot = lamp + rnd.rndInDisc(LAMP)
        val miss = distSquaredToSegment(tower, lerp(at, spot, foot), lerp(at, spot, top))
        if (miss < WIDE * WIDE) return 0f
        val far = at.vecTo(spot).length()
        return LIGHT / (1f + far * far / (FADE * FADE))
    }
}

private val day = List(HOURS) { Hour(PIf * (it + .5f) / HOURS) }

fun main(args: Array<String>) {
    val gart = Gart.of("tower02", SIZE, SIZE)
    println(gart)

    val g = gart.gartvas()
    val c = g.canvas
    c.scale(SIZE / PAGE.toFloat(), SIZE / PAGE.toFloat())
    c.drawImage(grains().image())

    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}

private fun grains(): Gartmap {
    val rnd = seededRandom(SEED)
    val map = Gartmap(Dimension(PAGE, PAGE))
    for (y in 0 until PAGE) for (x in 0 until PAGE) {
        val at = Point(x + .5f, y + .5f)
        val hour = day[x * HOURS / PAGE]
        var light = GRAIN * rnd.nextFloat()
        repeat(LOOKS) { light += hour.shine(at, rnd) / LOOKS }
        map[x, y] = lerpColor(BwColors.richBlack, BwColors.pureWhite, light)
    }
    return map
}
