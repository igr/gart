package dev.oblac.gart.whfast

import dev.oblac.gart.vector.Vec2
import kotlin.math.*

/**
 * Keplerian orbital elements in 2D.
 *
 * @param a Semi-major axis (negative for hyperbolic orbits)
 * @param e Eccentricity (0 = circular, 0 < e < 1 = ellipse, e = 1 = parabola, e > 1 = hyperbola)
 * @param omega Argument of periapsis (longitude of perihelion in 2D)
 * @param M Mean anomaly. It grows with time, whichever way the body goes
 * @param mu Gravitational parameter (G * (M1 + M2))
 * @param prograde True when the body goes round from +x to +y
 */
data class OrbitalElements2D(
    val a: Float,
    val e: Float,
    val omega: Float,
    val M: Float,
    val mu: Float,
    val prograde: Boolean = true
) {
    /**
     * Orbital period for elliptical orbits
     */
    val period: Float
        get() = if (a > 0 && e < 1) {
            2f * PI.toFloat() * sqrt(a * a * a / mu)
        } else {
            Float.POSITIVE_INFINITY
        }

    /**
     * Mean motion (radians per time unit)
     */
    val n: Float get() = sqrt(mu / abs(a * a * a))

    /**
     * Periapsis distance
     */
    val periapsis: Float get() = a * (1f - e)

    /**
     * Apoapsis distance (only valid for elliptic orbits)
     */
    val apoapsis: Float get() = if (e < 1f) a * (1f + e) else Float.POSITIVE_INFINITY

    /**
     * Specific orbital energy
     */
    val energy: Float get() = -mu / (2f * a)

    /**
     * Specific angular momentum magnitude
     */
    val angularMomentum: Float get() = sqrt(mu * a * (1f - e * e))

    companion object {
        /**
         * Create orbital elements from Cartesian state vectors.
         */
        fun fromCartesian(position: Vec2, velocity: Vec2, mu: Float): OrbitalElements2D {
            val x = position.x.toDouble()
            val y = position.y.toDouble()
            val vx = velocity.x.toDouble()
            val vy = velocity.y.toDouble()
            val r = hypot(x, y)
            val v2 = vx * vx + vy * vy
            val outward = x * vx + y * vy
            val prograde = x * vy - y * vx >= 0

            // Eccentricity vector: it points to the periapsis, and its length is e
            val ex = (v2 / mu - 1 / r) * x - outward / mu * vx
            val ey = (v2 / mu - 1 / r) * y - outward / mu * vy
            val e = hypot(ex, ey)

            // Semi-major axis from vis-viva equation
            val a = 1 / (2 / r - v2 / mu)

            // True anomaly: from the periapsis to the body, the way it goes. A circle has no periapsis, so
            // there it counts from the x axis
            val ahead = if (e > 0) atan2(ex * y - ey * x, ex * x + ey * y) else atan2(y, x)
            val nu = if (prograde) ahead else -ahead

            // Mean anomaly from true anomaly
            val M = if (e < 1) {
                val E = 2 * atan2(sqrt(1 - e) * sin(nu / 2), sqrt(1 + e) * cos(nu / 2))
                (E - e * sin(E)).mod(2 * PI)
            } else {
                val H = 2 * atanh(sqrt((e - 1) / (e + 1)) * tan(nu / 2))
                e * sinh(H) - H
            }

            return OrbitalElements2D(a.toFloat(), e.toFloat(), atan2(ey, ex).toFloat(), M.toFloat(), mu, prograde)
        }

        /**
         * Create elements for a circular orbit at given radius.
         */
        fun circular(radius: Float, mu: Float, omega: Float = 0f): OrbitalElements2D {
            return OrbitalElements2D(
                a = radius,
                e = 0f,
                omega = omega,
                M = 0f,
                mu = mu
            )
        }
    }
}
