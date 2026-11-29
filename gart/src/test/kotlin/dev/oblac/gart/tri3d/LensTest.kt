package dev.oblac.gart.tri3d

import dev.oblac.gart.angle.Degrees
import dev.oblac.gart.angle.Radians
import dev.oblac.gart.vector.Vec3
import org.jetbrains.skia.Point
import kotlin.math.atan
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class LensTest {

    @Test
    fun pinholeLooksAheadThroughTheMiddleOfThePage() {
        val ray = Lens.pinhole(Degrees(60f)).ray(Point(0f, 0f))
        assertNear(Vec3(0f, 0f, 1f), ray)
    }

    @Test
    fun pinholeTurnsTheRayAtTheSideByHalfTheFov() {
        // fov 90: the middle of the right side is 45 degrees off ahead
        val lens = Lens.pinhole(Degrees(90f))
        assertNear(Vec3(0.70710677f, 0f, 0.70710677f), lens.ray(Point(1f, 0f)))
        // y is down on the page and down in camera space
        assertNear(Vec3(0f, 0.70710677f, 0.70710677f), lens.ray(Point(0f, 1f)))
    }

    @Test
    fun pinholeGivesTheRaysOfACamera() {
        // a 100 x 80 page. half of its shorter dimension is 40 px, and the camera sees tan = (40 / 25) / 2 = 0.8 there
        val camera = Camera(screenCx = 50f, screenCy = 40f, scale = 25f, distance = 2f)
        val lens = Lens.pinhole(Radians(2f * atan(0.8f)))

        for ((sx, sy) in listOf(50f to 40f, 75f to 40f, 0f to 0f, 99.5f to 12.5f, 31f to 80f)) {
            val at = Point((sx - 50f) / 40f, (sy - 40f) / 40f)
            assertNear(camera.rayDirection(sx, sy), lens.ray(at))
        }
    }

    @Test
    fun pinholeRefusesAFovThatIsNotUnder180() {
        assertFailsWith<IllegalArgumentException> { Lens.pinhole(Degrees(180f)) }
        assertFailsWith<IllegalArgumentException> { Lens.pinhole(Degrees(0f)) }
    }

    @Test
    fun stereographicLooksAheadThroughTheMiddleOfThePage() {
        val ray = Lens.stereographic(Degrees(200f)).ray(Point(0f, 0f))
        assertNear(Vec3(0f, 0f, 1f), ray)
    }

    @Test
    fun stereographicTurnsTheRayAtTheSideByHalfTheFov() {
        // fov 120: the middle of the right side is 60 degrees off ahead
        val lens = Lens.stereographic(Degrees(120f))
        assertNear(Vec3(0.8660254f, 0f, 0.5f), lens.ray(Point(1f, 0f)))
        assertNear(Vec3(0f, -0.8660254f, 0.5f), lens.ray(Point(0f, -1f)))
    }

    @Test
    fun stereographicSeesToTheSideAndBehindTheEye() {
        // fov 180: the side of the page looks square to ahead, and a point at 2 looks back
        val lens = Lens.stereographic(Degrees(180f))
        assertNear(Vec3(1f, 0f, 0f), lens.ray(Point(1f, 0f)))
        assertNear(Vec3(0f, 1f, 0f), lens.ray(Point(0f, 1f)))
        assertNear(Vec3(0.8f, 0f, -0.6f), lens.ray(Point(2f, 0f)))
    }

    @Test
    fun stereographicRaysAreUnitVectors() {
        val lens = Lens.stereographic(Degrees(250f))
        for (at in listOf(Point(0.3f, -0.7f), Point(-1f, 1f), Point(1.6f, 0.2f))) {
            val length = lens.ray(at).length()
            assertTrue(kotlin.math.abs(length - 1f) <= 1e-5f, "length $length at $at")
        }
    }

    @Test
    fun stereographicRefusesAFovThatIsNotUnder360() {
        assertFailsWith<IllegalArgumentException> { Lens.stereographic(Degrees(360f)) }
        assertFailsWith<IllegalArgumentException> { Lens.stereographic(Degrees(-10f)) }
    }

    private fun assertNear(expected: Vec3, actual: Vec3, eps: Float = 1e-5f) {
        val off = (expected - actual).length()
        assertTrue(off <= eps, "expected $expected, got $actual")
    }
}
