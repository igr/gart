package reel

import dev.oblac.gart.color.space.ColorOKLAB
import dev.oblac.gart.vector.Vec3
import dev.oblac.gart.vector.average
import org.jetbrains.skia.Color4f

// a color the way the eye sees it, so near is also alike
internal fun lab(color: Int): Vec3 = ColorOKLAB.of(Color4f(color)).let { Vec3(it.l, it.a, it.b) }

internal fun far(a: Vec3, b: Vec3) = (a - b).dot(a - b)

/**
 * The colors a picture is made of, found in [some] of its px: [most] of them, or less when the next
 * one would be nearer than [alike] to one that is there already. K-means.
 */
internal fun inksOf(some: List<Vec3>, most: Int, alike: Float): List<Vec3> {
    var inks = listOf(some.first())
    while (inks.size < most) {
        val next = some.maxBy { s -> inks.minOf { far(it, s) } }
        if (inks.minOf { far(it, next) } < alike) break
        inks = inks + next
    }
    repeat(12) {
        val near = some.groupBy { s -> inks.minBy { far(it, s) } }
        inks = inks.map { near[it]?.average() ?: it }
    }
    return inks
}
