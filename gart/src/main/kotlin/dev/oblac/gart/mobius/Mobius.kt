package dev.oblac.gart.mobius

import dev.oblac.gart.math.Complex
import dev.oblac.gart.math.sqrt

/**
 * The map `z -> (a z + b) / (c z + d)` of the complex plane. It bends the plane, but a circle
 * always goes to a circle (or to a straight line). The four numbers are scaled so that
 * `a d - b c = 1`.
 */
class Mobius private constructor(val a: Complex, val b: Complex, val c: Complex, val d: Complex, @Suppress("UNUSED_PARAMETER") scaled: Unit) {

    /** How the map moves: 2 is a pure shift with one fixed point, others turn or pull. */
    val trace: Complex get() = a + d

    operator fun invoke(z: Complex): Complex = (a * z + b) / (c * z + d)

    /** First [other], then this one. */
    operator fun times(other: Mobius) = Mobius(
        a * other.a + b * other.c, a * other.b + b * other.d,
        c * other.a + d * other.c, c * other.b + d * other.d, Unit
    )

    /** The map that undoes this one. */
    fun inverse() = Mobius(d, -b, -c, a, Unit)

    /** The point where everything ends up when the map is applied again and again. */
    fun sink(): Complex {
        if (c.normSquared() == 0.0) return b / (d - a)
        val root = sqrt(trace * trace - 4.0)
        val p = (a - d + root) / (c * 2.0)
        val q = (a - d - root) / (c * 2.0)
        // both stay where they are. the map pulls to the one where it makes things smaller
        return if ((c * p + d).normSquared() >= (c * q + d).normSquared()) p else q
    }

    companion object {
        /** The map with these four numbers, scaled. `a d - b c` must not be 0. */
        operator fun invoke(a: Complex, b: Complex, c: Complex, d: Complex): Mobius {
            val det = a * d - b * c
            require(det.normSquared() > 0.0) { "a d - b c is 0, so all points go to one" }
            val s = sqrt(det)
            return Mobius(a / s, b / s, c / s, d / s, Unit)
        }

        val IDENTITY = Mobius(Complex.ONE, Complex.ZERO, Complex.ZERO, Complex.ONE, Unit)
    }
}

/**
 * Two maps, a and b, whose commutator `a b A B` is a pure shift, so that the points they pile up
 * form one closed line (the recipe of Grandma in "Indra's Pearls"). [ta] and [tb] are their traces.
 *
 * The list is a, b and then what undoes them, so the opposite of map i is `(i + 2) % 4`.
 */
internal fun mobiusPair(ta: Complex, tb: Complex): List<Mobius> {
    val i = Complex.i
    val p = ta * tb
    val tab = (p - sqrt(p * p - (ta * ta + tb * tb) * 4.0)) / 2.0
    val z = (tab - 2.0) * tb / (tb * tab - ta * 2.0 + i * tab * 2.0)
    val a = Mobius(ta / 2.0, (ta * tab - tb * 2.0 + i * 4.0) / ((tab * 2.0 + 4.0) * z), (ta * tab - tb * 2.0 - i * 4.0) * z / (tab * 2.0 - 4.0), ta / 2.0)
    val b = Mobius((tb - i * 2.0) / 2.0, tb / 2.0, tb / 2.0, (tb + i * 2.0) / 2.0)
    return listOf(a, b, a.inverse(), b.inverse())
}

// the product of the maps, the last one first
internal fun List<Mobius>.word(letters: List<Int>): Mobius = letters.fold(Mobius.IDENTITY) { w, k -> w * this[k] }
