package pixelmania.cardo

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.fx.tossGrain
import dev.oblac.gart.gfx.drawImage
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import kotlin.random.Random

/*
 * cardo - the hinge. four long edges cut across the page, each is white on one side and black on
 * the other. where they lie over each other the light flips: odd is white, even is black.
 *
 * then they swing, each on its own hinge. a dot looks four times, and every look is at another
 * moment of the swing. most dots see the same thing each time and stay flat. only where an edge
 * went past they cant agree, and thats all the grain there is. nothing is blurred.
 */
private const val PAGE = 1024 // dots a side

private val SIZE = pi("size", 1024, 256..16384) // bigger dots, never more of them
private val SEED = pi("seed", 2)
private val DICE = pi("dice", 1) // other dots, same picture
private val OUT = ps("out", "cardo")

private val EDGES = pi("edges", 4, 1..12)
private val SWING = pf("swing", 1f, 0f..4f) // 0 nails them all shut

private class Edge(private val hinge: Point, private val from: Float, private val by: Float) {
    fun lights(at: Point, moment: Float) = hinge.vecTo(at).cross(Vec2.of(from + by * moment)) > 0f
}

private val edges = seededRandom(SEED).let { rnd ->
    List(EDGES) {
        Edge(
            hinge = Point(PAGE * rnd.between(.12f, .88f), PAGE * rnd.between(.12f, .88f)),
            from = rnd.nextFloat() * PIf,
            by = SWING * rnd.between(.16f, .62f) * (if (rnd.nextBoolean()) 1 else -1)
        )
    }
}

// all the edges at the same moment. i gave each its own once and the thin threads at the crossings were gone
private fun look(at: Point, rnd: Random): Float {
    val moment = rnd.nextFloat()
    return (edges.count { it.lights(at, moment) } % 2).toFloat()
}

fun main(args: Array<String>) {
    val gart = Gart.of("cardo", SIZE, SIZE)
    val g = gart.gartvas()
    val c = g.canvas
    c.scale(SIZE / PAGE.toFloat(), SIZE / PAGE.toFloat())
    c.drawImage(tossGrain(Dimension(PAGE, PAGE), DICE, light = ::look).image())

    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
