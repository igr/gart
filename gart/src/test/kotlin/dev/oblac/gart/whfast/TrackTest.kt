package dev.oblac.gart.whfast

import dev.oblac.gart.vector.Vec2
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrackTest {

    private fun assertNear(want: Vec2, got: Vec2, off: Float, what: String = "") =
        assertTrue((want - got).length() < off, "$what: $got is not $want")

    private fun twoPlanets() = NBodySystem2D().addCentralBody(1f)
        .addCircularOrbit(1f, 0.01f, 0.3f)
        .addCircularOrbit(1.7f, 0.005f, 2f)

    /** Newton's law by brute force for one grain, with the star and the planets moving as well. */
    private fun newton(bodies: List<Body2D>, time: Double, steps: Int): Vec2 {
        val x = DoubleArray(bodies.size) { bodies[it].position.x.toDouble() }
        val y = DoubleArray(bodies.size) { bodies[it].position.y.toDouble() }
        val vx = DoubleArray(bodies.size) { bodies[it].velocity.x.toDouble() }
        val vy = DoubleArray(bodies.size) { bodies[it].velocity.y.toDouble() }
        val h = time / steps
        fun move(by: Double) { for (i in x.indices) { x[i] += vx[i] * by; y[i] += vy[i] * by } }
        move(h / 2)
        repeat(steps) { k ->
            for (i in x.indices) for (j in x.indices) if (i != j) {
                val r = hypot(x[j] - x[i], y[j] - y[i])
                vx[i] += h * bodies[j].mass * (x[j] - x[i]) / (r * r * r)
                vy[i] += h * bodies[j].mass * (y[j] - y[i]) / (r * r * r)
            }
            move(if (k == steps - 1) h / 2 else h)
        }
        return Vec2(x.last() - x[0], y.last() - y[0])
    }

    @Test
    fun `dust moves the way Newton says`() {
        val system = twoPlanets()
        val start = Body2D(Vec2(-0.6f, 0.2f), Vec2(-0.4f, -1.1f), 0f)
        val want = newton(system.bodies + start, 30.0, 400_000)
        val track = system.track(0.02f, 1500)
        val grain = Grain(start.position, start.velocity)
        track.carry(grain)
        assertNear(want, grain.position, 1e-3f)
        // and the planets do change its way
        val alone = Grain(start.position, start.velocity)
        NBodySystem2D().addCentralBody(1f).track(0.02f, 1500).carry(alone)
        assertTrue((alone.position - grain.position).length() > 0.02f)
    }

    @Test
    fun `dust carried in parts ends at the same place`() {
        val track = twoPlanets().track(0.1f, 400)
        val whole = track.grain(0.7, 1.0)
        val parts = track.grain(0.7, 1.0)
        track.carry(whole)
        for (k in 0 until 400 step 8) track.carry(parts, k, k + 8)
        assertNear(whole.position, parts.position, 1e-6f)
    }

    @Test
    fun `a track knows where the bodies were after every step`() {
        val system = twoPlanets()
        val track = system.track(0.1f, 50)
        val again = twoPlanets()
        for (step in 0..50) {
            for (i in 0..2) assertNear(again.bodies[i].position, track.at(step, i), 1e-6f, "body $i step $step")
            if (step < 50) again.step(0.1f)
        }
        // the system itself has gone the same way
        assertEquals(again.time, system.time, 1e-5f)
        for (i in 0..2) assertNear(again.bodies[i].position, system.bodies[i].position, 1e-6f, "body $i")
    }

    @Test
    fun `a grain on a round orbit stays on it when nothing else pulls`() {
        val track = NBodySystem2D(2f).addCentralBody(2f).track(0.1f, 30)
        assertEquals(3.0, track.time, 1e-6)
        val grain = track.grain(4.0, 0.5)
        track.carry(grain)
        // G M = 4, so it turns by sqrt(4 / 64) = 0.25 in one unit of time
        assertEquals(4.0, grain.distance, 1e-9)
        assertEquals(1.25, grain.angle, 1e-6)
    }

    @Test
    fun `a track is only for a system with a body in the middle`() {
        assertThrows<IllegalArgumentException> { NBodySystem2D.figureEight().track(0.01f, 10) }
        assertThrows<IllegalArgumentException> { NBodySystem2D().track(0.01f, 10) }
    }

    @Test
    fun `a track has an end`() {
        val track = twoPlanets().track(0.1f, 10)
        assertThrows<IllegalArgumentException> { track.carry(track.grain(0.7, 0.0), 5, 11) }
        assertThrows<IllegalArgumentException> { track.carry(track.grain(0.7, 0.0), 6, 5) }
    }
}
