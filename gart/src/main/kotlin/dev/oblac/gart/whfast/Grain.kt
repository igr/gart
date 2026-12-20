package dev.oblac.gart.whfast

import dev.oblac.gart.vector.Vec2
import kotlin.math.abs
import kotlin.math.asinh
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

private const val TAU = 2 * Math.PI

/**
 * A place and a speed, seen from the central body. Both are doubles: with floats, a round orbit is
 * off by a sixth of its size after a hundred rounds.
 */
class Grain internal constructor(internal var x: Double, internal var y: Double, internal var vx: Double, internal var vy: Double) {

    constructor(position: Vec2, velocity: Vec2) :
        this(position.x.toDouble(), position.y.toDouble(), velocity.x.toDouble(), velocity.y.toDouble())

    val position: Vec2 get() = Vec2(x, y)
    val velocity: Vec2 get() = Vec2(vx, vy)

    /** How far it is from the central body. */
    val distance: Double get() = sqrt(x * x + y * y)

    /** Its direction from the central body, in radians, `-PI..PI`. */
    val angle: Double get() = atan2(y, x)

    internal fun kick(ax: Double, ay: Double, dt: Double) {
        vx += ax * dt
        vy += ay * dt
    }

    /**
     * Moves the grain for [dt] along its orbit round a mass, where [mu] is G times that mass. It is
     * exact for every orbit, in both directions, for every [dt], also a negative one.
     *
     * It solves Kepler's equation in the variable s, where ds = dt / r. In this form there is no
     * special case for a round orbit, which has no nearest point to measure an angle from.
     */
    internal fun drift(mu: Double, dt: Double) {
        if (dt == 0.0) return
        val r0 = distance
        val beta = 2 * mu / r0 - (vx * vx + vy * vy) // mu / a
        if (beta < 0) {
            val spin = x * vy - y * vx
            val e2 = 1 - beta * spin * spin / (mu * mu)
            if (e2 > 1.02) return fly(mu, dt, -mu / beta, sqrt(e2), if (spin < 0) -1 else 1)
        }
        val eta = x * vx + y * vy
        val zeta = mu - beta * r0

        // whole rounds end where they began
        var h = dt
        if (beta > 0 && h * h * beta * beta * beta > TAU * TAU * mu * mu) h %= TAU * mu / (beta * sqrt(beta))

        // the start of the series for s. it is nearly the answer when the move is short
        var s = h / r0
        val bend = eta * s / (2 * r0)
        val near = 1 - bend + 2 * bend * bend - zeta * s * s / (6 * r0)
        if (near in 0.5..1.5) s *= near

        // the time grows with s, so the answer always stays between lo and hi
        var lo = if (h > 0) 0.0 else Double.NEGATIVE_INFINITY
        var hi = if (h > 0) Double.POSITIVE_INFINITY else 0.0
        var last = Double.POSITIVE_INFINITY
        var g1 = 0.0
        var g2 = 0.0
        var g3 = 0.0
        for (round in 0 until 200) {
            val z = beta * s * s
            val c2: Double
            val c3: Double
            if (abs(z) < 1) {
                // series, summed in pairs: the processor does the pairs side by side
                val z2 = z * z
                val z4 = z2 * z2
                c2 = (1 / 2.0 - z * (1 / 24.0)) + z2 * (1 / 720.0 - z * (1 / 40320.0)) +
                    z4 * ((1 / 3628800.0 - z * (1 / 479001600.0)) + z2 * (1 / 87178291200.0 - z * (1 / 20922789888000.0)))
                c3 = (1 / 6.0 - z * (1 / 120.0)) + z2 * (1 / 5040.0 - z * (1 / 362880.0)) +
                    z4 * ((1 / 39916800.0 - z * (1 / 6227020800.0)) + z2 * (1 / 1307674368000.0 - z * (1 / 355687428096000.0)))
            } else if (z > 0) {
                val a = sqrt(z)
                c2 = (1 - cos(a)) / z
                c3 = (a - sin(a)) / (z * a)
            } else {
                val a = min(sqrt(-z), 300.0) // far past the answer, and more would overflow
                c2 = (cosh(a) - 1) / -z
                c3 = (sinh(a) - a) / (-z * a)
            }
            g2 = s * s * c2
            g3 = s * s * s * c3
            g1 = s - beta * g3
            val g0 = 1 - beta * g2

            val late = r0 * s + eta * g2 + zeta * g3 - h
            val r = r0 + eta * g1 + zeta * g2
            val d = late / r
            if (abs(d) <= 1e-8 * abs(s)) {
                // so near that one straight step does the rest
                g3 -= d * g2
                g2 -= d * g1
                g1 -= d * g0
                break
            }
            if (late > 0) hi = s else lo = s
            var next = s - late / (r - d * (eta * g0 + zeta * g1) / 2)
            // outside, or too slow: cut the gap in two
            if (!(next > lo && next < hi) || abs(next - s) > last / 2) next = when {
                hi == Double.POSITIVE_INFINITY -> min(s - d, 3 * s)
                lo == Double.NEGATIVE_INFINITY -> max(s - d, 3 * s)
                else -> (lo + hi) / 2
            }
            last = abs(next - s)
            s = next
        }

        val r = r0 + eta * g1 + zeta * g2
        val f = -mu * g2 / r0 // less 1, and so is gv: what is left is small, and it rounds better
        val g = h - mu * g3
        val fv = -mu * g1 / (r0 * r)
        val gv = -mu * g2 / r
        val nx = x + (f * x + g * vx)
        val ny = y + (f * y + g * vy)
        vx += fv * x + gv * vx
        vy += fv * y + gv * vy
        x = nx
        y = ny
    }

    // the same move on a hyperbola of size a, from its nearest point. the sums in drift lose all their
    // digits when a fast grain comes in from far away
    private fun fly(mu: Double, dt: Double, a: Double, e: Double, side: Int) {
        val pull = mu / distance
        val v2 = vx * vx + vy * vy
        val outward = x * vx + y * vy
        // the way to the nearest point
        val px = ((v2 - pull) * x - outward * vx) / (mu * e)
        val py = ((v2 - pull) * y - outward * vy) / (mu * e)
        val h0 = asinh(outward / (e * sqrt(mu * a)))
        val h = KeplerSolver.solveHyperbolic(e * sinh(h0) - h0 + sqrt(mu / a) / a * dt, e)
        val c = cosh(h)
        val s = sinh(h)
        val wide = side * sqrt(e * e - 1)
        val speed = sqrt(mu / a) / (e * c - 1)
        x = a * ((e - c) * px - wide * s * py)
        y = a * ((e - c) * py + wide * s * px)
        vx = speed * (-s * px - wide * c * py)
        vy = speed * (-s * py + wide * c * px)
    }

    override fun toString() = "Grain(position=$position, velocity=$velocity)"
}
