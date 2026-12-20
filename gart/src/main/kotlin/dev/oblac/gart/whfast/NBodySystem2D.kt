package dev.oblac.gart.whfast

import dev.oblac.gart.vector.Vec2
import kotlin.math.PI

/**
 * High-level wrapper for N-body simulation using the Wisdom-Holman integrator.
 * Manages the simulation state and provides convenient methods for setup and evolution.
 *
 * Add a central body first: it stays at the origin, and everything is seen from it. A system without
 * one works too (see [figureEight]), then all bodies move. [WHIntegrator2D] says how long a step can be.
 *
 * @param G Gravitational constant (default: 1 for normalized units)
 */
class NBodySystem2D(
    val G: Float = 1f
) {
    private var orbits = Orbits(emptyList(), G.toDouble())
    private var clock = 0.0

    /** Current time in the simulation */
    val time: Float get() = clock.toFloat()

    /** Read-only list of bodies */
    val bodies: List<Body2D> get() = orbits.bodies()

    /** Number of bodies in the system */
    val size: Int get() = orbits.size

    /** Total mass of the system */
    val totalMass: Float get() = bodies.sumOf { it.mass.toDouble() }.toFloat()

    /** Total energy (kinetic + potential), seen from the center of mass. It stays the same. */
    val energy: Float get() = orbits.energy().toFloat()

    /** Total angular momentum (scalar in 2D) round the center of mass. It stays the same. */
    val angularMomentum: Float get() = orbits.spin().toFloat()

    /** Center of mass position */
    val centerOfMass: Vec2 get() = WHIntegrator2D.centerOfMass(bodies)

    private fun use(bodies: List<Body2D>): NBodySystem2D {
        orbits = Orbits(bodies, G.toDouble())
        return this
    }

    /**
     * Add a central body (star) at the origin.
     */
    fun addCentralBody(mass: Float, name: String = "Star") = use(listOf(Body2D.atOrigin(mass, name)) + bodies)

    /**
     * Add a body with explicit position and velocity.
     */
    fun addBody(
        position: Vec2,
        velocity: Vec2,
        mass: Float,
        name: String = ""
    ) = use(bodies + Body2D(position, velocity, mass, name))

    /**
     * Add a body in a circular orbit at the given distance from the central body.
     */
    fun addCircularOrbit(
        distance: Float,
        mass: Float,
        startAngle: Float = 0f,
        prograde: Boolean = true,
        name: String = ""
    ): NBodySystem2D {
        require(size > 0) { "Add central body first" }

        return use(bodies + Body2D.circularOrbit(Vec2.of(startAngle) * distance, mass, bodies[0].mass, G, prograde, name))
    }

    /**
     * Add a body from orbital elements.
     */
    fun addFromElements(
        elements: OrbitalElements2D,
        mass: Float,
        name: String = ""
    ): NBodySystem2D {
        val (position, velocity) = CoordinateTransform.toCartesian(elements)
        return use(bodies + Body2D(position, velocity, mass, name))
    }

    /**
     * Advance the simulation by one time step.
     */
    fun step(dt: Float, scheme: WHIntegrator2D.Scheme = WHIntegrator2D.Scheme.DKD) = advance(dt, 1, scheme)

    /**
     * Advance the simulation by multiple time steps. A negative [dt] goes back in time.
     */
    fun advance(dt: Float, steps: Int, scheme: WHIntegrator2D.Scheme = WHIntegrator2D.Scheme.DKD) {
        orbits.advance(dt.toDouble(), steps, scheme)
        clock += steps * dt.toDouble()
    }

    /**
     * Advance until a specific time is reached.
     */
    fun advanceTo(targetTime: Float, dt: Float, scheme: WHIntegrator2D.Scheme = WHIntegrator2D.Scheme.DKD) {
        val left = targetTime - clock
        if (left <= 0) return
        advance(dt, (left / dt).toInt(), scheme)
        // the last step is shorter
        orbits.advance(targetTime - clock, 1, scheme)
        clock = targetTime.toDouble()
    }

    /**
     * Advance the simulation like [advance] does, and remember the way of the bodies for dust to follow:
     * ```
     * val track = system.track(0.05f, 1000)
     * val grain = track.grain(0.7, angle)
     * track.carry(grain)
     * ```
     * Only for a system with a central body.
     */
    fun track(dt: Float, steps: Int): Track {
        require(orbits.centered) { "dust needs a central body" }
        val track = Track(orbits, G.toDouble(), dt.toDouble(), steps)
        clock += track.time
        return track
    }

    /**
     * Get orbital elements for a specific body (relative to central body).
     */
    fun getOrbitalElements(bodyIndex: Int): OrbitalElements2D? {
        if (bodyIndex <= 0 || bodyIndex >= size) return null

        val first = bodies[0]
        val body = bodies[bodyIndex]
        return OrbitalElements2D.fromCartesian(body.position - first.position, body.velocity - first.velocity, G * (first.mass + body.mass))
    }

    /**
     * Clear all bodies and reset time.
     */
    fun reset() {
        use(emptyList())
        clock = 0.0
    }

    /**
     * Create a snapshot of the current state.
     */
    fun snapshot(): List<Body2D> = bodies

    /**
     * Restore from a snapshot.
     */
    fun restore(snapshot: List<Body2D>, time: Float = 0f) {
        use(snapshot)
        clock = time.toDouble()
    }

    companion object {
        /**
         * Create an inner solar system simulation (normalized units).
         * Uses units where G=1, Sun mass=1, Earth orbit=1 AU, period=2π.
         */
        fun innerSolarSystem(): NBodySystem2D {
            return NBodySystem2D(G = 1f).apply {
                addCentralBody(1f, "Sun")
                // Mercury
                addCircularOrbit(0.387f, 1.66e-7f, 0f, true, "Mercury")
                // Venus
                addCircularOrbit(0.723f, 2.45e-6f, PI.toFloat() / 3f, true, "Venus")
                // Earth
                addCircularOrbit(1f, 3e-6f, PI.toFloat() * 2f / 3f, true, "Earth")
                // Mars
                addCircularOrbit(1.524f, 3.23e-7f, PI.toFloat(), true, "Mars")
            }
        }

        /**
         * Create a two-body system (useful for testing).
         */
        fun twoBody(
            centralMass: Float,
            orbitingMass: Float,
            distance: Float,
            eccentricity: Float = 0f,
            G: Float = 1f
        ): NBodySystem2D {
            val system = NBodySystem2D(G)
            system.addCentralBody(centralMass, "Central")

            if (eccentricity == 0f) {
                system.addCircularOrbit(distance, orbitingMass, name = "Orbiter")
            } else {
                // Elliptical orbit starting at periapsis
                val a = distance / (1f - eccentricity) // semi-major axis from periapsis
                val mu = G * (centralMass + orbitingMass)
                val elements = OrbitalElements2D(a, eccentricity, 0f, 0f, mu)
                system.addFromElements(elements, orbitingMass, "Orbiter")
            }

            return system
        }

        /**
         * Create a three-body figure-8 orbit (special stable solution). No body is in the middle, so it
         * needs short steps: 0.005 is fine. One round takes 6.3259.
         */
        fun figureEight(G: Float = 1f): NBodySystem2D {
            // Chenciner-Montgomery figure-8 solution (normalized)
            val x1 = 0.97000436f
            val y1 = -0.24308753f
            val vx3 = -0.93240737f
            val vy3 = -0.86473146f

            return NBodySystem2D(G).apply {
                addBody(Vec2(x1, y1), Vec2(vx3 / 2f, vy3 / 2f), 1f, "Body1")
                addBody(Vec2(-x1, -y1), Vec2(vx3 / 2f, vy3 / 2f), 1f, "Body2")
                addBody(Vec2.ZERO, Vec2(-vx3, -vy3), 1f, "Body3")
            }
        }
    }
}
