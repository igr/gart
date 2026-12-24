package pixelmania.tower

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.gfx.Circle
import dev.oblac.gart.gfx.plus
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.math.rndInDisc
import dev.oblac.gart.math.seededRandom
import org.jetbrains.skia.Point
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

const val GRAINS = 1024

private const val LOOKS = 4
private const val DUST = .03f
private const val LIGHT = .85f
private const val FADE = 700f

class Tower(center: Point, wide: Float, private val foot: Float, tall: Float) {
    private val plan = Circle(center, wide / 2).rect()
    private val top = min(tall, 1f)

    fun hides(spot: Point, at: Point): Boolean {
        val ray = at.vecTo(spot)
        val x0 = (plan.left - at.x) / ray.x
        val x1 = (plan.right - at.x) / ray.x
        val y0 = (plan.top - at.y) / ray.y
        val y1 = (plan.bottom - at.y) / ray.y
        return maxOf(min(x0, x1), min(y0, y1), foot) < minOf(max(x0, x1), max(y0, y1), top)
    }
}

class Lamp(private val center: Point, private val radius: Float) {
    fun shine(at: Point, tower: Tower, rnd: Random): Float {
        val spot = center + rnd.rndInDisc(radius)
        if (tower.hides(spot, at)) return 0f
        val far = at.vecTo(spot).length() / FADE
        return LIGHT / (1f + far * far).pow(1.5f)
    }
}

fun grains(seed: Int, light: (Point, Random) -> Float): Gartmap {
    val rnd = seededRandom(seed)
    val map = Gartmap(Dimension(GRAINS, GRAINS))
    for (y in 0 until GRAINS) for (x in 0 until GRAINS) {
        val at = Point(x + .5f, y + .5f)
        val lit = (1..LOOKS).count { rnd.nextFloat() < DUST + light(at, rnd) }
        map[x, y] = lerpColor(BwColors.pureBlack, BwColors.pureWhite, lit / LOOKS.toFloat())
    }
    return map
}
