package dev.oblac.gart.whfast

import dev.oblac.gart.vector.Vec2
import kotlin.math.sqrt

/**
 * Represents a celestial body in 2D space.
 * In a system with a central body, position and velocity are seen from that body.
 *
 * @param position Position vector (x, y)
 * @param velocity Velocity vector (vx, vy)
 * @param mass Mass of the body (in arbitrary units, typically solar masses)
 * @param name Optional name for identification
 */
data class Body2D(
    val position: Vec2,
    val velocity: Vec2,
    val mass: Float,
    val name: String = ""
) {
    /**
     * Kinetic energy of the body: 0.5 * m * v^2
     */
    val kineticEnergy: Float get() = 0.5f * mass * velocity.dot(velocity)

    /**
     * Distance from origin
     */
    val distanceFromOrigin: Float get() = position.length()

    /**
     * Speed (magnitude of velocity)
     */
    val speed: Float get() = velocity.length()

    /**
     * Returns a new body with updated position
     */
    fun withPosition(newPosition: Vec2) = copy(position = newPosition)

    /**
     * Returns a new body with updated velocity
     */
    fun withVelocity(newVelocity: Vec2) = copy(velocity = newVelocity)

    /**
     * Returns a new body with position offset by delta
     */
    fun offsetPosition(delta: Vec2) = copy(position = position + delta)

    /**
     * Returns a new body with velocity offset by delta (kick)
     */
    fun kick(deltaV: Vec2) = copy(velocity = velocity + deltaV)

    /**
     * Returns a new body drifted by time dt (position updated by velocity * dt)
     */
    fun drift(dt: Float) = copy(position = position + velocity * dt)

    companion object {
        /**
         * Creates a body at rest at the origin
         */
        fun atOrigin(mass: Float, name: String = "") = Body2D(
            position = Vec2.ZERO,
            velocity = Vec2.ZERO,
            mass = mass,
            name = name
        )

        /**
         * Creates a body with circular orbit velocity at given position around central mass.
         * @param position Initial position
         * @param mass Mass of this body
         * @param centralMass Mass of the central body
         * @param prograde True for counter-clockwise orbit, false for clockwise
         */
        fun circularOrbit(
            position: Vec2,
            mass: Float,
            centralMass: Float,
            G: Float = 1f,
            prograde: Boolean = true,
            name: String = ""
        ): Body2D {
            val r = position.length()
            val speed = sqrt(G * (centralMass + mass) / r)
            // Velocity perpendicular to position vector
            val direction = if (prograde) 1f else -1f
            val velocity = position.perpendicular().normalize() * speed * direction
            return Body2D(position, velocity, mass, name)
        }
    }
}
