package dev.oblac.gart.tri3d

import dev.oblac.gart.vector.Vec3
import kotlin.test.Test
import kotlin.test.assertEquals

class FaceTest {

    @Test
    fun theNormalOfAThinFaceThatIsFarFromTheOriginIsNotZero() {
        // this face is 7071 long and its area is 0.5. the two products for its normal are near
        // 25 million and differ by 1, and a float cannot hold that
        val a = Vec3(0f, 0f, 5f)
        val b = Vec3(5000f, 5001f, 5f)
        val c = Vec3(4999f, 5000f, 5f)

        assertEquals(Vec3(0f, 0f, 1f), Face(a, b, c, color = 1).normal())
        assertEquals(Vec3(0f, 0f, -1f), Face(a, c, b, color = 1).normal())
    }
}
