package dev.oblac.gart.whfast

import dev.oblac.gart.math.seededRandom
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GrainTest {

    @Test
    fun `a very fast grain flies on nearly straight`() {
        for (speed in listOf(1e2, 1e4, 1e7)) for (way in listOf(0.0, 1.0, 2.0, 3.1)) {
            val g = Grain(1.0, 0.0, speed * cos(way), speed * sin(way))
            g.drift(1.0, 0.25)
            val far = speed * 0.25
            assertTrue(hypot(g.x - 1 - far * cos(way), g.y - far * sin(way)) < 0.05 * far, "speed $speed way $way: $g")
            assertEquals(speed, hypot(g.vx, g.vy), 0.01 * speed, "speed $speed way $way")
        }
    }

    @Test
    fun `one long move is the same as two short ones`() {
        val rnd = seededRandom(7)
        repeat(20_000) {
            // from nearly falling into the star to leaving for good, near and far, forward and back
            val r = 10.0.pow(rnd.nextDouble(-2.0, 1.0))
            val speed = rnd.nextDouble(0.05, 3.0) * r.pow(-0.5)
            val way = rnd.nextDouble(0.1, PI - 0.1) * if (rnd.nextBoolean()) 1 else -1
            val dt = 10.0.pow(rnd.nextDouble(-2.0, 1.5)) * r.pow(1.5) * if (rnd.nextBoolean()) 1 else -1
            val share = rnd.nextDouble(0.1, 0.9)

            val one = Grain(r, 0.0, speed * cos(way), speed * sin(way))
            val two = Grain(r, 0.0, speed * cos(way), speed * sin(way))
            one.drift(1.0, dt)
            two.drift(1.0, dt * share)
            two.drift(1.0, dt * (1 - share))
            val off = hypot(one.x - two.x, one.y - two.y) / maxOf(r, one.distance)
            assertTrue(off < 1e-7, "r $r speed $speed way $way dt $dt: $one or $two, off $off")
            // and it stays on the same orbit
            val energy = speed * speed / 2 - 1 / r
            val scale = 1 / one.distance + speed * speed + 1 / r
            assertTrue(abs((one.vx * one.vx + one.vy * one.vy) / 2 - 1 / one.distance - energy) < 1e-9 * scale, "energy, r $r speed $speed way $way dt $dt")
        }
    }
}
