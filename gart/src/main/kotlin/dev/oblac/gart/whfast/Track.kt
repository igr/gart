package dev.oblac.gart.whfast

import dev.oblac.gart.vector.Vec2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The way the bodies of a system took, step by step, for dust to follow. Dust has no mass: the bodies
 * pull it, and it pulls nothing. So every grain can go by itself, many of them at the same time on
 * all cores, and a million grains cost no more than a million times one.
 *
 * [NBodySystem2D.track] makes it. It keeps every step in memory.
 */
class Track internal constructor(orbits: Orbits, private val G: Double, private val dt: Double, val steps: Int) {
    private val size = orbits.size
    private val mu = G * orbits.masses[0]
    private val pull = DoubleArray(size) { G * orbits.masses[it] }

    // the places after every step, and in the middle of every step, where the kicks are
    private val end = DoubleArray((steps + 1) * size * 2)
    private val mid = DoubleArray(steps * size * 2)
    // what the bodies do to the central one. we look from there, so dust feels it the other way round
    private val back = DoubleArray(steps * 2)

    /** How long the track is, in units of time. */
    val time: Double get() = steps * dt

    init {
        fun write(to: DoubleArray, row: Int) {
            for (i in 0 until size) {
                to[(row * size + i) * 2] = orbits.seen[i].x
                to[(row * size + i) * 2 + 1] = orbits.seen[i].y
            }
        }
        write(end, 0)
        for (k in 0 until steps) {
            orbits.drift(dt / 2)
            write(mid, k)
            for (i in 1 until size) {
                val b = orbits.seen[i]
                val far = pull[i] / (b.distance * b.distance * b.distance)
                back[k * 2] -= far * b.x
                back[k * 2 + 1] -= far * b.y
            }
            orbits.kick(dt)
            orbits.drift(dt / 2)
            write(end, k + 1)
        }
    }

    /** Where a body of the system is after [step] steps, seen from the central body. */
    fun at(step: Int, body: Int): Vec2 = Vec2(end[(step * size + body) * 2], end[(step * size + body) * 2 + 1])

    /** A new grain on a round orbit. [angle] is in radians. */
    fun grain(distance: Double, angle: Double): Grain {
        val speed = sqrt(mu / distance)
        return Grain(distance * cos(angle), distance * sin(angle), -speed * sin(angle), speed * cos(angle))
    }

    /** Carries a grain from step [from] to step [to]. */
    fun carry(grain: Grain, from: Int = 0, to: Int = steps) {
        require(from in 0..to && to <= steps) { "a track of $steps steps has no part from $from to $to" }
        if (from == to) return
        grain.drift(mu, dt / 2)
        for (k in from until to) {
            var ax = back[k * 2]
            var ay = back[k * 2 + 1]
            for (i in 1 until size) {
                val dx = mid[(k * size + i) * 2] - grain.x
                val dy = mid[(k * size + i) * 2 + 1] - grain.y
                val d2 = dx * dx + dy * dy
                val near = pull[i] / (d2 * sqrt(d2))
                ax += near * dx
                ay += near * dy
            }
            grain.kick(ax, ay, dt)
            grain.drift(mu, if (k == to - 1) dt / 2 else dt)
        }
    }
}
