package dev.oblac.gart.fx

import dev.oblac.gart.Dimension
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.math.seededRandom
import org.jetbrains.skia.Point
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GrainTest {

    private val d = Dimension(40, 30)

    private fun dots(seed: Int = 1, dust: Float = 0f, light: (Point, Random) -> Float) =
        tossGrain(d, seed, dust = dust, light = light).use { it.pixels.toList() }

    @Test
    fun `full light is flat white, no light is flat black`() {
        assertTrue(dots { _, _ -> 1f }.all { it == BwColors.pureWhite })
        assertTrue(dots { _, _ -> 0f }.all { it == BwColors.pureBlack })
    }

    @Test
    fun `dust leaves a few specks in the black`() {
        // a dot stays black with 0.97^4, so about 138 of the 1200 get a speck
        val specks = dots(dust = 0.03f) { _, _ -> 0f }.count { it != BwColors.pureBlack }
        assertTrue(specks in 90..190, "$specks specks")
    }

    @Test
    fun `a dot gets the share of its tosses that hit`() {
        val greys = dots { _, _ -> 0.5f }.map { it and 0xFF }
        assertEquals(setOf(0, 63, 127, 191, 255), greys.toSet())
        assertEquals(127.0, greys.average(), 6.0)
    }

    @Test
    fun `a seed always gives the same dots`() {
        assertEquals(dots(seed = 5) { _, _ -> 0.5f }, dots(seed = 5) { _, _ -> 0.5f })
        assertNotEquals(dots(seed = 5) { _, _ -> 0.5f }, dots(seed = 6) { _, _ -> 0.5f })
    }

    @Test
    fun `light is asked once for each toss, at the middle of the dot, row by row`() {
        val asked = mutableListOf<Point>()
        tossGrain(Dimension(2, 2), 1, tosses = 2) { at, _ ->
            asked += at
            0f
        }.close()
        val middles = listOf(Point(0.5f, 0.5f), Point(1.5f, 0.5f), Point(0.5f, 1.5f), Point(1.5f, 1.5f))
        assertEquals(middles.flatMap { listOf(it, it) }, asked)
    }

    // the finished pieces depend on this order and on the defaults. change one and every picture changes
    @Test
    fun `a toss draws its own number first and then lets light draw`() {
        val rnd = seededRandom(7)
        val want = List(d.area) {
            val hits = (1..4).count { rnd.nextFloat() < 0.03f + rnd.nextFloat() }
            lerpColor(BwColors.pureBlack, BwColors.pureWhite, hits / 4f)
        }
        assertEquals(want, tossGrain(d, 7) { _, r -> r.nextFloat() }.use { it.pixels.toList() })
    }
}
