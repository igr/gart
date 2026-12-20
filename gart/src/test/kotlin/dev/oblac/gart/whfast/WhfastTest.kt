package dev.oblac.gart.whfast

import dev.oblac.gart.math.PIf
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.vector.Vec2
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WhfastTest {

    private fun assertNear(want: Vec2, got: Vec2, off: Float, what: String = "") =
        assertTrue((want - got).length() < off, "$what: $got is not $want")

    private fun star(mass: Float = 1f) = NBodySystem2D().addCentralBody(mass)

    // sun, jupiter and saturn, but heavier, so that they pull each other harder
    private fun twoPlanets() = star()
        .addFromElements(OrbitalElements2D(1f, 0.05f, 0.2f, 0f, 1.004f), 0.004f)
        .addFromElements(OrbitalElements2D(1.83f, 0.055f, 1.6f, 2f, 1.001f), 0.001f)

    /** Newton's law by brute force, in doubles. The check that shares no code with the package. */
    private fun newton(bodies: List<Body2D>, time: Double, steps: Int): List<Body2D> {
        val n = bodies.size
        fun slope(s: DoubleArray) = DoubleArray(4 * n).also { out ->
            for (i in 0 until n) {
                out[4 * i] = s[4 * i + 2]
                out[4 * i + 1] = s[4 * i + 3]
                for (j in 0 until n) if (i != j) {
                    val x = s[4 * j] - s[4 * i]
                    val y = s[4 * j + 1] - s[4 * i + 1]
                    val r = hypot(x, y)
                    out[4 * i + 2] += bodies[j].mass * x / (r * r * r)
                    out[4 * i + 3] += bodies[j].mass * y / (r * r * r)
                }
            }
        }
        var s = DoubleArray(4 * n) { i ->
            val b = bodies[i / 4]
            listOf(b.position.x, b.position.y, b.velocity.x, b.velocity.y)[i % 4].toDouble()
        }
        val h = time / steps
        repeat(steps) {
            fun ahead(k: DoubleArray, by: Double) = DoubleArray(4 * n) { s[it] + k[it] * by }
            val k1 = slope(s)
            val k2 = slope(ahead(k1, h / 2))
            val k3 = slope(ahead(k2, h / 2))
            val k4 = slope(ahead(k3, h))
            s = DoubleArray(4 * n) { s[it] + h / 6 * (k1[it] + 2 * k2[it] + 2 * k3[it] + k4[it]) }
        }
        return bodies.mapIndexed { i, b -> b.copy(position = Vec2(s[4 * i], s[4 * i + 1]), velocity = Vec2(s[4 * i + 2], s[4 * i + 3])) }
    }

    private fun List<Body2D>.seenFromFirst() = map { it.position - first().position }

    @Test
    fun `elements made from a place and a speed give the same place and speed`() {
        for (a in listOf(0.4f, 1f, 3f)) for (e in listOf(0f, 0.001f, 0.3f, 0.9f)) for (i in 0 until 12) {
            val (p, v) = CoordinateTransform.toCartesian(OrbitalElements2D(a, e, 0.7f, i * TAUf / 12, 1f))
            // and the same orbit the other way round
            for (speed in listOf(v, v * -1f)) {
                val (q, w) = CoordinateTransform.toCartesian(OrbitalElements2D.fromCartesian(p, speed, 1f))
                assertNear(p, q, 2e-5f * a, "place, a $a e $e step $i")
                assertNear(speed, w, 2e-5f * speed.length(), "speed, a $a e $e step $i")
            }
        }
    }

    @Test
    fun `one planet alone is back after one round`() {
        for (a in listOf(0.387f, 1f, 2f)) for (e in listOf(0f, 0.3f, 0.6f, 0.95f)) {
            val orbit = OrbitalElements2D(a, e, 0.4f, 1f, 1f)
            val s = star().addFromElements(orbit, 0f)
            val from = s.bodies[1].position
            var turned = 0f
            repeat(400) {
                val before = s.bodies[1].position
                s.step(orbit.period / 400)
                turned += before.angleTo(s.bodies[1].position)
            }
            assertEquals(TAUf, turned, 1e-3f, "a $a e $e")
            assertNear(from, s.bodies[1].position, 1e-4f * a, "a $a e $e")
        }
    }

    @Test
    fun `a nearly round orbit is still on time after a hundred rounds`() {
        for (a in listOf(0.387f, 1f, 2f)) {
            val orbit = OrbitalElements2D(a, 0.001f, 0f, 1f, 1f)
            val s = star().addFromElements(orbit, 0f)
            val from = s.bodies[1].position
            s.advance(orbit.period / 30, 3000)
            assertNear(from, s.bodies[1].position, 1e-3f * a, "a $a")
        }
    }

    @Test
    fun `a planet that goes the other way keeps going the other way`() {
        val s = star().addCircularOrbit(1f, 0f, prograde = false)
        s.step(0.5f)
        assertNear(Vec2(0.8776f, -0.4794f), s.bodies[1].position, 1e-3f) // cos and -sin of 0.5
    }

    @Test
    fun `a planet faster than the escape speed flies away`() {
        val fast = Body2D(Vec2(1f, 0f), Vec2(0.4f, 1.6f), 0f)
        val want = newton(listOf(Body2D.atOrigin(1f), fast), 30.0, 60_000)[1].position
        val s = star().addBody(fast.position, fast.velocity, 0f)
        s.advance(1f, 30)
        assertNear(want, s.bodies[1].position, 1e-3f)
    }

    @Test
    fun `planets pull each other the way Newton says`() {
        val s = twoPlanets()
        val want = newton(s.bodies, 60.0, 60_000).seenFromFirst()
        s.advance(0.01f, 6000)
        for (i in 1..2) assertNear(want[i], s.bodies[i].position, 2e-3f, "planet $i")
    }

    @Test
    fun `both schemes give the same orbit`() {
        val a = twoPlanets().apply { advance(0.01f, 2000, WHIntegrator2D.Scheme.DKD) }
        val b = twoPlanets().apply { advance(0.01f, 2000, WHIntegrator2D.Scheme.KDK) }
        for (i in 1..2) assertNear(a.bodies[i].position, b.bodies[i].position, 1e-3f, "planet $i")
        assertTrue((a.bodies[1].position - twoPlanets().bodies[1].position).length() > 0.1f)
    }

    @Test
    fun `the energy does not drift`() {
        val s = twoPlanets()
        val start = s.energy
        repeat(50) { part ->
            s.advance(TAUf / 20, 20 * 60)
            assertTrue(abs(s.energy / start - 1) < 2e-4f, "after ${60 * (part + 1)} rounds: $start is now ${s.energy}")
        }
    }

    @Test
    fun `time can run backwards`() {
        val s = twoPlanets()
        val from = s.bodies
        s.advance(0.2f, 5000)
        s.advance(-0.2f, 5000)
        for (i in 1..2) assertNear(from[i].position, s.bodies[i].position, 1e-4f, "planet $i")
    }

    @Test
    fun `a heavy planet on a round orbit keeps its distance`() {
        val s = star().addCircularOrbit(1f, 0.05f)
        repeat(100) {
            s.step(0.1f)
            assertEquals(1f, s.bodies[1].position.length(), 1e-4f)
        }
    }

    @Test
    fun `three equal bodies chase each other along an eight`() {
        val round = 6.32591398f
        val s = NBodySystem2D.figureEight()
        val from = s.bodies.map { it.position }
        // after a third of a round each one stands where another one began
        s.advance(round / 6000, 2000)
        val third = s.bodies.map { it.position }
        for (p in third) assertTrue(from.any { (it - p).length() < 1e-2f }, "$p is none of $from")
        for (i in 0..2) assertTrue((third[i] - from[i]).length() > 0.9f, "body $i did not move")
        s.advance(round / 6000, 4000)
        for (i in 0..2) assertNear(from[i], s.bodies[i].position, 1e-2f, "body $i")
    }

    @Test
    fun `plain bodies take the same way as a system`() {
        val s = twoPlanets()
        val bodies = s.bodies
        s.advance(0.05f, 300)
        val end = WHIntegrator2D().integrate(bodies, 0.05f, 300)
        val all = WHIntegrator2D().integrateWithHistory(bodies, 0.05f, 300)
        assertEquals(301, all.size)
        assertEquals(bodies, all.first())
        for (i in 0..2) {
            assertNear(s.bodies[i].position, end[i].position, 1e-5f, "body $i")
            assertNear(s.bodies[i].position, all.last()[i].position, 1e-5f, "body $i")
        }
    }

    @Test
    fun `the solver solves Kepler's equation`() {
        for (e in listOf(0f, 0.2f, 0.7f, 0.99f)) for (i in 0 until 40) {
            val m = i * TAUf / 40
            val big = KeplerSolver.solveElliptic(m, e)
            assertEquals(m, big - e * sin(big), 2e-6f, "e $e m $m")
        }
        for (e in listOf(1.1f, 2f, 5f)) for (m in listOf(-40f, -3f, -0.1f, 0f, 0.1f, 3f, 40f)) {
            val h = KeplerSolver.solveHyperbolic(m, e)
            assertEquals(m, (e * kotlin.math.sinh(h) - h), 1e-5f * (1 + abs(m)), "e $e m $m")
        }
    }

    @Test
    fun `an orbit has the period of the third law`() {
        assertEquals(TAUf, OrbitalElements2D(1f, 0.3f, 0f, 0f, 1f).period, 1e-5f)
        assertEquals((2 * PI * sqrt(8.0 / 4.0)).toFloat(), OrbitalElements2D(2f, 0f, 0f, 0f, 4f).period, 1e-5f)
        assertEquals(2 * PIf, NBodySystem2D.innerSolarSystem().getOrbitalElements(3)!!.period, 1e-3f)
    }
}
