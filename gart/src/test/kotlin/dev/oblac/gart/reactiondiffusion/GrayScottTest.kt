package dev.oblac.gart.reactiondiffusion

import org.junit.jupiter.api.Test
import kotlin.test.assertTrue

class GrayScottTest {

    @Test
    fun `the defaults stay finite and keep a pattern`() {
        val rd = GrayScott(64, 64)
        rd.stampU(32, 32, 6, 0.5f)
        rd.stampV(32, 32, 6, 0.25f)
        repeat(8000) { rd.step() }
        val v = List(64 * 64) { rd.displayValue(it % 64, it / 64) }
        assertTrue(v.all { it.isFinite() && it in 0f..1f })
        assertTrue(v.max() - v.min() > 0.1f)
    }
}
