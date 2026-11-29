package dev.oblac.gart.color

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import kotlin.test.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PremultiplyTest {

    @Test
    fun anOpaqueColorStaysAsItIs() {
        assertEquals(0xFF3366CC.toInt(), premultiply(0xFF3366CC.toInt()))
    }

    @Test
    fun aClearColorLosesItsChannels() {
        assertEquals(0, premultiply(0x00FF8040))
    }

    @Test
    fun aHalfClearColorIsHalfAsBright() {
        // 255 * 128 / 255 = 128, 64 * 128 / 255 = 32.1
        assertEquals(0x80802000.toInt(), premultiply(0x80FF4000.toInt()))
    }

    @Test
    fun givesTheColorThatSkiaKeeps() {
        val g = Gartvas(Dimension(1, 1))
        for (color in listOf(0x80FF4000, 0x01FFFFFF, 0xFE010203, 0x7F7F7F7F, 0x33C8962B, 0xC01D4B49).map { it.toInt() }) {
            g.canvas.clear(color)
            val kept = Gartmap(g).use { it.pixels[0] }
            assertEquals(kept, premultiply(color), "color ${Integer.toHexString(color)}")
        }
    }

    @Test
    fun unpremultiplyBringsTheColorBackWithinOneStep() {
        // the way there rounds, so the way back can be one step off. alpha comes back as it was
        for (color in listOf(0x80FF4000, 0xC01D4B49, 0xFE010203).map { it.toInt() }) {
            val back = unpremultiply(premultiply(color))
            assertEquals(alpha(color), alpha(back))
            assertTrue(abs(red(color) - red(back)) <= 1, "red of ${Integer.toHexString(color)}")
            assertTrue(abs(green(color) - green(back)) <= 1, "green of ${Integer.toHexString(color)}")
            assertTrue(abs(blue(color) - blue(back)) <= 1, "blue of ${Integer.toHexString(color)}")
        }
    }
}
