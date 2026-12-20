package dev.oblac.gart.whfast

import dev.oblac.gart.vector.Vec2

/**
 * Wisdom-Holman (WHFast) symplectic integrator for 2D orbits: a few bodies round a heavy one.
 *
 * One step has two parts:
 * - drift: every body goes along its own ellipse round the first body. This part is exact.
 * - kick: the bodies pull each other for the time of the step. This part is an approximation.
 *
 * The pulls between planets are tiny against the pull of the star, so a step can be long: 20 steps
 * for the shortest round are enough. The energy error stays small and does not grow, so a million
 * rounds are as good as a hundred. When two bodies come very near each other, the step is too long
 * for them and the result is wrong. Bodies of equal mass work too, but need much shorter steps.
 *
 * When the first body rests at the origin, it stays there, and the result is what you see from it.
 * When it does not, the first body moves as well.
 *
 * All steps of one call are done in doubles. Between calls the bodies are rounded to floats, so for
 * a long run use [integrate] or [NBodySystem2D], not [step] in a loop.
 *
 * @param G Gravitational constant
 */
class WHIntegrator2D(val G: Float = 1f) {

    /**
     * Integration scheme to use.
     */
    enum class Scheme {
        /** Drift-Kick-Drift: half drift, full kick, half drift */
        DKD,
        /** Kick-Drift-Kick: half kick, full drift, half kick */
        KDK
    }

    /**
     * Perform one integration step.
     *
     * @param bodies List of bodies (first body is the central mass)
     * @param dt Time step, negative goes back in time
     * @param scheme Integration scheme (DKD or KDK)
     * @return Updated list of bodies
     */
    fun step(bodies: List<Body2D>, dt: Float, scheme: Scheme = Scheme.DKD): List<Body2D> = integrate(bodies, dt, 1, scheme)

    /**
     * Integrate for multiple steps.
     *
     * @param bodies Initial state
     * @param dt Time step per iteration
     * @param steps Number of steps
     * @param scheme Integration scheme
     * @return Final state
     */
    fun integrate(bodies: List<Body2D>, dt: Float, steps: Int, scheme: Scheme = Scheme.DKD): List<Body2D> {
        val orbits = Orbits(bodies, G.toDouble())
        orbits.advance(dt.toDouble(), steps, scheme)
        return orbits.bodies()
    }

    /**
     * Integrate and collect all intermediate states (for visualization/analysis).
     *
     * @param bodies Initial state
     * @param dt Time step per iteration
     * @param steps Number of steps
     * @param scheme Integration scheme
     * @return List of states at each time step, the initial state first
     */
    fun integrateWithHistory(bodies: List<Body2D>, dt: Float, steps: Int, scheme: Scheme = Scheme.DKD): List<List<Body2D>> {
        val orbits = Orbits(bodies, G.toDouble())
        return listOf(bodies) + List(steps) {
            orbits.advance(dt.toDouble(), 1, scheme)
            orbits.bodies()
        }
    }

    companion object {
        /**
         * Total energy of the bodies (kinetic + potential) as they are given. It includes the energy
         * of the system as a whole when its center of mass moves; [NBodySystem2D.energy] leaves that out.
         */
        fun totalEnergy(bodies: List<Body2D>, G: Float = 1f): Float {
            var kinetic = 0f
            var potential = 0f

            for (i in bodies.indices) {
                kinetic += bodies[i].kineticEnergy

                for (j in i + 1 until bodies.size) {
                    val r = (bodies[j].position - bodies[i].position).length()
                    if (r > 1e-10f) {
                        potential -= G * bodies[i].mass * bodies[j].mass / r
                    }
                }
            }

            return kinetic + potential
        }

        /**
         * Compute total angular momentum of the system (scalar in 2D).
         */
        fun totalAngularMomentum(bodies: List<Body2D>): Float {
            return bodies.sumOf { body ->
                (body.position.cross(body.velocity) * body.mass).toDouble()
            }.toFloat()
        }

        /**
         * Compute center of mass position.
         */
        fun centerOfMass(bodies: List<Body2D>): Vec2 {
            val totalMass = bodies.sumOf { it.mass.toDouble() }.toFloat()
            var com = Vec2.ZERO
            for (body in bodies) {
                com += body.position * body.mass
            }
            return com / totalMass
        }

        /**
         * Compute center of mass velocity.
         */
        fun centerOfMassVelocity(bodies: List<Body2D>): Vec2 {
            val totalMass = bodies.sumOf { it.mass.toDouble() }.toFloat()
            var comVel = Vec2.ZERO
            for (body in bodies) {
                comVel += body.velocity * body.mass
            }
            return comVel / totalMass
        }
    }
}
