package dev.oblac.gart.gfx

import dev.oblac.gart.math.PIf
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Point
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class PointMiscTest {

    private val a = Point(1f, 2f)
    private val b = Point(4f, 6f)

    @Test
    fun vecToGoesFromThisPointToTheOther() {
        assertEquals(Vec2(3f, 4f), a.vecTo(b))
        assertEquals(Vec2(-3f, -4f), b.vecTo(a))
    }

    @Test
    fun vecToTheSamePointIsZero() {
        assertEquals(Vec2.ZERO, a.vecTo(a))
    }

    @Test
    fun offsetByVecToLandsOnTheOtherPoint() {
        val p = a.offset(a.vecTo(b))
        assertEquals(b.x, p.x)
        assertEquals(b.y, p.y)
    }

    @Test
    fun angleToIsTheDirectionFromThisPointToTheOther() {
        val o = Point(2f, 3f)
        assertEquals(0f, o.angleTo(Point(5f, 3f)).radians)
        assertEquals(PIf / 2f, o.angleTo(Point(2f, 7f)).radians, 1e-6f)
        assertEquals(PIf, o.angleTo(Point(-1f, 3f)).radians, 1e-6f)
        assertEquals(-PIf / 4f, o.angleTo(Point(3f, 2f)).radians, 1e-6f)
    }
}
