package dev.oblac.gart.whfast

import kotlin.math.sqrt

/**
 * The bodies of a system in doubles, all seen from the first one, and the steps that move them.
 *
 * When the first body rests at the origin, it stays there and the result is what you see from it.
 * When it does not, all bodies move and their center of mass goes straight on.
 */
internal class Orbits(private val start: List<Body2D>, private val G: Double) {
    val size = start.size
    val masses = DoubleArray(size) { start[it].mass.toDouble() }
    private val total = masses.sum()
    private val seat = start.firstOrNull()?.let { Grain(it.position, it.velocity) } ?: Grain(0.0, 0.0, 0.0, 0.0)
    val centered = size > 0 && seat.x == 0.0 && seat.y == 0.0 && seat.vx == 0.0 && seat.vy == 0.0
    val seen = Array(size) {
        val b = Grain(start[it].position, start[it].velocity)
        Grain(b.x - seat.x, b.y - seat.y, b.vx - seat.vx, b.vy - seat.vy)
    }
    private val middle = center().let { Grain(seat.x + it.x, seat.y + it.y, seat.vx + it.vx, seat.vy + it.vy) }

    // the center of mass, seen from the first body
    private fun center(): Grain {
        val c = Grain(0.0, 0.0, 0.0, 0.0)
        if (total > 0) for (i in 0 until size) {
            val share = masses[i] / total
            c.x += share * seen[i].x
            c.y += share * seen[i].y
            c.vx += share * seen[i].vx
            c.vy += share * seen[i].vy
        }
        return c
    }

    /** Takes [steps] steps of [dt]. Two half moves that meet are done as one. */
    fun advance(dt: Double, steps: Int, scheme: WHIntegrator2D.Scheme) {
        if (steps < 1) return
        val drift = scheme == WHIntegrator2D.Scheme.DKD
        if (drift) drift(dt / 2) else kick(dt / 2)
        for (k in 1 until steps) if (drift) {
            kick(dt)
            drift(dt)
        } else {
            drift(dt)
            kick(dt)
        }
        if (drift) {
            kick(dt)
            drift(dt / 2)
        } else {
            drift(dt)
            kick(dt / 2)
        }
    }

    /** Every body goes along its own ellipse round the first one. */
    fun drift(dt: Double) {
        for (i in 1 until size) seen[i].drift(G * (masses[0] + masses[i]), dt)
        middle.x += middle.vx * dt
        middle.y += middle.vy * dt
    }

    /** The bodies pull each other, and they pull the first one, which is where we look from. */
    fun kick(dt: Double) {
        if (size < 3) return
        // all pulls come from the places, and the places do not change here
        for (i in 1 until size) {
            val a = seen[i]
            var ax = 0.0
            var ay = 0.0
            for (j in 1 until size) if (j != i && masses[j] != 0.0) {
                val b = seen[j]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val d2 = dx * dx + dy * dy
                val r2 = b.x * b.x + b.y * b.y
                val near = G * masses[j] / (d2 * sqrt(d2))
                val far = G * masses[j] / (r2 * sqrt(r2))
                ax += near * dx - far * b.x
                ay += near * dy - far * b.y
            }
            a.kick(ax, ay, dt)
        }
    }

    /** The bodies as they are now. */
    fun bodies(): List<Body2D> {
        val at = if (centered) seat else center().let { Grain(middle.x - it.x, middle.y - it.y, middle.vx - it.vx, middle.vy - it.vy) }
        return start.mapIndexed { i, b ->
            val s = seen[i]
            val now = Grain(at.x + s.x, at.y + s.y, at.vx + s.vx, at.vy + s.vy)
            b.copy(position = now.position, velocity = now.velocity)
        }
    }

    /** Kinetic and potential energy, seen from the center of mass. */
    fun energy(): Double {
        val c = center()
        var e = -total * (c.vx * c.vx + c.vy * c.vy) / 2
        for (i in 0 until size) {
            val a = seen[i]
            e += masses[i] * (a.vx * a.vx + a.vy * a.vy) / 2
            for (j in 0 until i) e -= G * masses[i] * masses[j] / Grain(a.x - seen[j].x, a.y - seen[j].y, 0.0, 0.0).distance
        }
        return e
    }

    /** Angular momentum round the center of mass. */
    fun spin(): Double {
        val c = center()
        return seen.indices.sumOf { masses[it] * (seen[it].x * seen[it].vy - seen[it].y * seen[it].vx) } - total * (c.x * c.vy - c.y * c.vx)
    }
}
