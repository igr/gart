package dev.oblac.gart.tri3d

import dev.oblac.gart.angle.Angle
import dev.oblac.gart.vector.Vec3
import org.jetbrains.skia.Point
import kotlin.math.tan

/**
 * A lens gives each point of the page its ray.
 *
 * [Camera] is a pinhole: it sees less than 180 degrees, and a straight line stays straight.
 * Other lenses can see more, and they can bend lines. [Scene.renderLens] draws a mesh through a
 * lens.
 */
fun interface Lens {

    /**
     * The ray through the point [at] of the page.
     *
     * [at] is from the middle of the page, x to the right and y down. The unit of the two
     * coordinates is half of the shorter dimension of the page. On a page of 8 x 4 pixels, x
     * goes from -2 to 2 and y from -1 to 1. The ray is a unit vector in camera space: x to the
     * right, y down, z ahead.
     */
    fun ray(at: Point): Vec3

    companion object {

        /**
         * The lens of [Camera]: a straight line in space is a straight line on the page.
         * [fov] is the angle that the page sees along its shorter dimension. It must be more
         * than 0 and less than 180 degrees.
         */
        fun pinhole(fov: Angle): Lens {
            require(fov.degrees > 0f && fov.degrees < 180f) { "a pinhole sees more than 0 and less than 180 degrees, not ${fov.degrees}" }
            val side = tan(fov.radians / 2f)
            return Lens { at -> Vec3(at.x * side, at.y * side, 1f).normalize() }
        }

        /**
         * A stereographic lens. It keeps each angle: a straight line in space is an arc of a
         * circle on the page, and a small circle stays a circle. If [fov] is more than 180
         * degrees, the lens also sees behind the eye.
         *
         * [fov] is the angle that the page sees along its shorter dimension. It must be more
         * than 0 and less than 360 degrees.
         */
        fun stereographic(fov: Angle): Lens {
            require(fov.degrees > 0f && fov.degrees < 360f) { "a stereographic lens sees more than 0 and less than 360 degrees, not ${fov.degrees}" }
            val side = tan(fov.radians / 4f)
            return Lens { at ->
                val a = at.x * side
                val b = at.y * side
                val r2 = a * a + b * b
                val s = 2f / (1f + r2)
                Vec3(a * s, b * s, (1f - r2) / (1f + r2))
            }
        }
    }
}
