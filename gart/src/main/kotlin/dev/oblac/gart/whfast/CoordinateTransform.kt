package dev.oblac.gart.whfast

import dev.oblac.gart.vector.Vec2
import kotlin.math.*

/**
 * Coordinate transformations for orbital mechanics in 2D.
 * Handles conversions between Cartesian state vectors and Keplerian orbital elements.
 */
object CoordinateTransform {

    /**
     * Convert Keplerian orbital elements to Cartesian state vectors.
     * Returns Pair<position, velocity>.
     */
    fun toCartesian(elements: OrbitalElements2D): Pair<Vec2, Vec2> {
        val e = elements.e.toDouble()
        val a = abs(elements.a.toDouble())
        val mu = elements.mu.toDouble()

        // x axis to the periapsis, y axis the way the body goes there
        val x: Double
        val y: Double
        val vx: Double
        val vy: Double
        if (e < 1) {
            val E = KeplerSolver.solveElliptic(elements.M.toDouble(), e)
            val speed = sqrt(mu / a) / (1 - e * cos(E))
            x = a * (cos(E) - e)
            y = a * sqrt(1 - e * e) * sin(E)
            vx = -speed * sin(E)
            vy = speed * sqrt(1 - e * e) * cos(E)
        } else {
            val H = KeplerSolver.solveHyperbolic(elements.M.toDouble(), e)
            val speed = sqrt(mu / a) / (e * cosh(H) - 1)
            x = a * (e - cosh(H))
            y = a * sqrt(e * e - 1) * sinh(H)
            vx = -speed * sinh(H)
            vy = speed * sqrt(e * e - 1) * cosh(H)
        }

        // Rotate to inertial frame
        val c = cos(elements.omega.toDouble())
        val s = sin(elements.omega.toDouble())
        val side = if (elements.prograde) 1.0 else -1.0
        return Vec2(x * c - side * y * s, x * s + side * y * c) to Vec2(vx * c - side * vy * s, vx * s + side * vy * c)
    }

    /**
     * Convert Cartesian state vectors to Keplerian orbital elements.
     */
    fun toOrbitalElements(position: Vec2, velocity: Vec2, mu: Float): OrbitalElements2D {
        return OrbitalElements2D.fromCartesian(position, velocity, mu)
    }

    /**
     * Advance orbital elements by time dt (analytical Kepler propagation).
     */
    fun advanceOrbit(elements: OrbitalElements2D, dt: Float): OrbitalElements2D {
        // Mean motion
        val n = sqrt(elements.mu / abs(elements.a * elements.a * elements.a))

        // Advance mean anomaly
        val newM = elements.M + n * dt

        return elements.copy(M = newM)
    }

    /**
     * Convert from heliocentric to Jacobi coordinates.
     * Jacobi coordinates use the center of mass of all interior bodies.
     */
    fun toJacobi(bodies: List<Body2D>): List<Body2D> {
        if (bodies.isEmpty()) return emptyList()

        val result = mutableListOf<Body2D>()

        // First body stays at origin (central body)
        result.add(bodies[0].copy(position = Vec2.ZERO, velocity = Vec2.ZERO))

        // Cumulative mass and center of mass
        var totalMass = bodies[0].mass
        var comPosition = bodies[0].position * bodies[0].mass
        var comVelocity = bodies[0].velocity * bodies[0].mass

        for (i in 1 until bodies.size) {
            val body = bodies[i]

            // Position relative to center of mass of all interior bodies
            val comPos = comPosition / totalMass
            val comVel = comVelocity / totalMass

            val jacobiPos = body.position - comPos
            val jacobiVel = body.velocity - comVel

            result.add(body.copy(position = jacobiPos, velocity = jacobiVel))

            // Update center of mass
            totalMass += body.mass
            comPosition = comPosition + body.position * body.mass
            comVelocity = comVelocity + body.velocity * body.mass
        }

        return result
    }

    /**
     * Convert from Jacobi to heliocentric coordinates.
     */
    fun fromJacobi(jacobiBodies: List<Body2D>): List<Body2D> {
        if (jacobiBodies.isEmpty()) return emptyList()

        val result = mutableListOf<Body2D>()

        // First body at origin
        result.add(jacobiBodies[0])

        var totalMass = jacobiBodies[0].mass
        var comPosition = jacobiBodies[0].position * jacobiBodies[0].mass
        var comVelocity = jacobiBodies[0].velocity * jacobiBodies[0].mass

        for (i in 1 until jacobiBodies.size) {
            val jacobiBody = jacobiBodies[i]

            // Convert back to heliocentric
            val comPos = comPosition / totalMass
            val comVel = comVelocity / totalMass

            val helioPos = jacobiBody.position + comPos
            val helioVel = jacobiBody.velocity + comVel

            val body = jacobiBody.copy(position = helioPos, velocity = helioVel)
            result.add(body)

            // Update center of mass with the converted position
            totalMass += body.mass
            comPosition = comPosition + body.position * body.mass
            comVelocity = comVelocity + body.velocity * body.mass
        }

        return result
    }
}
