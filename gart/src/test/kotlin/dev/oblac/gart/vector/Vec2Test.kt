package dev.oblac.gart.vector

import dev.oblac.gart.angle.Radians
import dev.oblac.gart.math.PIf
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class Vec2Test {

    @Test
    fun testAngle() {
        assertEquals(Radians.ZERO.value, Vec2(1f, 0f).angle.radians, 0.0001f)
        assertEquals(Radians.PI_HALF.value, Vec2(0f, 1f).angle.radians, 0.0001f)
        assertEquals(Radians.PI.value, Vec2(-1f, 0f).angle.radians, 0.0001f)
        assertEquals(Radians(-PIf / 2).value, Vec2(0f, -1f).angle.radians, 0.0001f)
    }

    @Test
    fun perpendicularIsAQuarterTurn() {
        assertEquals(Vec2(-4f, 3f), Vec2(3f, 4f).perpendicular())
        assertEquals(Vec2(-1f, 2f), Vec2(2f, 1f).perpendicular())
        assertEquals(0f, Vec2(3f, 4f).dot(Vec2(3f, 4f).perpendicular()))
    }

    @Test
    fun ofRadiansIsTheUnitVectorAtThatAngle() {
        assertEquals(Vec2(1f, 0f), Vec2.of(0f))
        assertEquals(Vec2.of(Radians(0.7f)), Vec2.of(0.7f))
        assertEquals(1f, Vec2.of(2.1f).length(), 0.0001f)
    }
}
