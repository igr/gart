package dev.oblac.gart.whfast

import kotlin.math.*

/**
 * Solves Kepler's equation and provides utilities for Keplerian motion.
 * Newton-Raphson iteration in doubles.
 */
object KeplerSolver {

    private const val MAX_ITERATIONS = 60
    private const val TOLERANCE = 1e-14

    /**
     * Solves Kepler's equation: M = E - e * sin(E)
     * Returns the eccentric anomaly E given mean anomaly M and eccentricity e.
     */
    fun solveElliptic(M: Float, e: Float): Float = solveElliptic(M.toDouble(), e.toDouble()).toFloat()

    /** [solveElliptic] in doubles. */
    fun solveElliptic(M: Double, e: Double): Double {
        val m = M.mod(2 * PI)
        // M grows with E, so the answer stays between these two
        var lo = m - e
        var hi = m + e
        var E = if (m < PI) m + 0.85 * e else m - 0.85 * e
        repeat(MAX_ITERATIONS) {
            val off = E - e * sin(E) - m
            if (off > 0) hi = E else lo = E
            var next = E - off / (1 - e * cos(E))
            if (next !in lo..hi) next = (lo + hi) / 2
            if (abs(next - E) <= TOLERANCE * 2 * PI) return next
            E = next
        }
        return E
    }

    /**
     * Solves the hyperbolic Kepler equation: M = e * sinh(H) - H
     * Returns the hyperbolic anomaly H given mean anomaly M and eccentricity e.
     */
    fun solveHyperbolic(M: Float, e: Float): Float = solveHyperbolic(M.toDouble(), e.toDouble()).toFloat()

    /** [solveHyperbolic] in doubles. */
    fun solveHyperbolic(M: Double, e: Double): Double {
        // always on the near side of the answer. the first step jumps over it, the others walk back
        var H = asinh(M / e)
        repeat(MAX_ITERATIONS) {
            val d = (e * sinh(H) - H - M) / (e * cosh(H) - 1)
            H -= d
            if (abs(d) <= TOLERANCE * (1 + abs(H))) return H
        }
        return H
    }

    /**
     * Convert eccentric anomaly E to true anomaly nu for elliptic orbits.
     */
    fun eccentricToTrue(E: Float, e: Float): Float {
        val beta = e / (1f + sqrt(1f - e * e))
        return E + 2f * atan2(beta * sin(E), 1f - beta * cos(E))
    }

    /**
     * Convert true anomaly nu to eccentric anomaly E for elliptic orbits.
     */
    fun trueToEccentric(nu: Float, e: Float): Float {
        return atan2(
            sqrt(1f - e * e) * sin(nu),
            e + cos(nu)
        )
    }

    /**
     * Convert hyperbolic anomaly H to true anomaly nu.
     */
    fun hyperbolicToTrue(H: Float, e: Float): Float {
        return 2f * atan2(
            sqrt(e + 1f) * sinh(H / 2f),
            sqrt(e - 1f) * cosh(H / 2f)
        )
    }

    /**
     * Compute radius from eccentric anomaly for elliptic orbit.
     */
    fun radiusFromEccentric(a: Float, e: Float, E: Float): Float {
        return a * (1f - e * cos(E))
    }

    /**
     * Compute radius from true anomaly.
     */
    fun radiusFromTrue(a: Float, e: Float, nu: Float): Float {
        val p = a * (1f - e * e) // Semi-latus rectum
        return p / (1f + e * cos(nu))
    }
}
