package dev.oblac.gart.tri3d

import dev.oblac.gart.vector.Vec3
import kotlin.math.abs

/**
 * A hit of a ray on a [face]. The point of the hit is `origin + t * dir`.
 */
data class Hit(val t: Float, val face: Face)

/**
 * Ray casting against a mesh. Each function tests every face. [MeshTree] gives the same
 * answers, and it tests only the faces near the ray.
 *
 * A ray is `origin + t * dir`. If `dir` is a unit vector, t is a distance in world units. A hit
 * counts only if t is more than `epsilon` and less than `maxT`.
 *
 * A ray that is parallel to a face does not hit it. The ray is parallel when its cosine to the
 * normal of the face is between -1e-4 and 1e-4, for a face of any size. A ray never hits a face
 * with no area.
 *
 * Faces that share an edge or a corner, with the same corner points, leave no gap between them.
 */
object RayMesh {

    /**
     * True when the ray hits a face of [mesh], for a shadow ray. It stops at the first face that
     * it finds.
     *
     * @param epsilon  with it, a ray that starts on a face does not hit that face. It is a
     *                 distance only, and it does not change the rule for a parallel ray.
     */
    fun isOccluded(
        origin: Vec3,
        dir: Vec3,
        mesh: Mesh,
        maxT: Float,
        epsilon: Float = 1e-4f,
    ): Boolean {
        for (face in mesh.faces) {
            val t = intersectT(origin, dir, face, maxT, epsilon)
            if (t != null) return true
        }
        return false
    }

    /**
     * The hit on the nearest face of [mesh], or null when the ray hits no face.
     *
     * The t of a hit is a Float, rounded from math in doubles. If two faces have the same Float
     * t, the hit is on the face that is first in the mesh. For two faces in one plane, the
     * doubles can differ in the last bits, but the Floats are almost always equal. So the order
     * of the mesh chooses between the two faces, not the noise of the double math.
     */
    fun firstHit(
        origin: Vec3,
        dir: Vec3,
        mesh: Mesh,
        maxT: Float = Float.MAX_VALUE,
        epsilon: Float = 1e-4f,
    ): Hit? {
        var bestT = Float.MAX_VALUE
        var bestFace: Face? = null
        for (face in mesh.faces) {
            val t = intersectT(origin, dir, face, maxT, epsilon) ?: continue
            if (t < bestT) {
                bestT = t
                bestFace = face
            }
        }
        return bestFace?.let { Hit(bestT, it) }
    }

    /**
     * The t of the hit of the ray on [face], or null. The math is in doubles. It rounds the t to
     * a Float, and the Float must be more than [epsilon] and less than [maxT].
     *
     * When the faces at an edge or a corner have the same corner points, a ray through that place
     * hits at least one of them. The rule for a parallel ray still applies to each face.
     *
     * At a fold, the ray sees the two faces of an edge on the same side of the edge. A ray exactly
     * through that edge only touches the fold. Rounding puts the ray on the edge or beside it. So
     * the ray hits the two faces or none of them.
     */
    internal fun intersectT(
        origin: Vec3,
        dir: Vec3,
        face: Face,
        maxT: Float,
        epsilon: Float,
    ): Float? {
        // The corners and the ray are floats, and the math is in doubles. A float drops a thin
        // face that is far from the origin, and it moves the distance of a grazing hit.
        val ray = dir.exact()
        val eye = origin.exact()
        // The ray sees each corner as a point on a page, and itself as the point (0, 0) of that
        // page. It hits the face when (0, 0) is on the same side of the three edges, and a
        // side of 0 is on the two sides. A corner has one point on the page for all the faces
        // that share it, and a side never gets the sign of the other side, so no ray passes
        // between those faces. The point of a corner is rounded, so a ray that is exactly on
        // an edge can be a little beside it on the page. Most rays miss the face, so this
        // test is the first one.
        val page = Page(ray)
        val toA = face.a.exact() - eye
        val toB = face.b.exact() - eye
        val toC = face.c.exact() - eye
        val ax = page.x(toA)
        val ay = page.y(toA)
        val bx = page.x(toB)
        val by = page.y(toB)
        val cx = page.x(toC)
        val cy = page.y(toC)
        val sideA = side(bx, by, cx, cy)
        val sideB = side(cx, cy, ax, ay)
        if (opposite(sideA, sideB)) return null
        val sideC = side(ax, ay, bx, by)
        if (opposite(sideA, sideC) || opposite(sideB, sideC)) return null

        val corner = face.a.exact()
        val edge1 = face.b.exact() - corner
        val edge2 = face.c.exact() - corner
        val turn = edge1.dot(ray.cross(edge2))
        // turn = |dir| * |normal| * cosine, and |normal| is twice the area of the face. Compare
        // the squares, so that the limit is the cosine alone and a small face is not dropped.
        val normal = edge1.cross(edge2)
        val normalSquare = normal.dot(normal)
        if (normalSquare == 0.0) return null // the corners are on one line
        if (turn * turn <= PARALLEL * PARALLEL * normalSquare * ray.dot(ray)) return null // ray parallel to triangle

        val q = (eye - corner).cross(edge1)
        val t = (1.0 / turn * edge2.dot(q)).toFloat()
        return if (t > epsilon && t < maxT) t else null
    }

    /**
     * The side of the point (0, 0) at the edge from (px, py) to (qx, qy) on a page. It is more
     * than 0 on one side of the edge and less than 0 on the other side. It is 0 when (0, 0) is
     * on the line of the edge.
     *
     * Rounding keeps the order of two numbers. So the result never has the sign of the other
     * side. It has the correct sign for the points that it gets, or it is 0.
     */
    private fun side(px: Double, py: Double, qx: Double, qy: Double) = px * qy - py * qx

    private fun opposite(side1: Double, side2: Double) = (side1 < 0.0 && side2 > 0.0) || (side1 > 0.0 && side2 < 0.0)

    // a ray is parallel to a face when the cosine between the ray and the normal of the face
    // is between minus this and this
    private const val PARALLEL = 1e-4

    // a vector of doubles, for the triangle test only
    private class Exact(val x: Double, val y: Double, val z: Double) {
        operator fun minus(o: Exact) = Exact(x - o.x, y - o.y, z - o.z)
        fun dot(o: Exact) = x * o.x + y * o.y + z * o.z
        fun cross(o: Exact) = Exact(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    }

    /**
     * The page across a ray. It is flat, and the ray goes through it at the point (0, 0). A
     * point of space is on the page where the line from that point along the ray meets it.
     */
    private class Page(private val ray: Exact) {
        // the axis that the ray goes along most. the page keeps the other two axes
        private val axis = when {
            abs(ray.x) >= abs(ray.y) && abs(ray.x) >= abs(ray.z) -> 0
            abs(ray.y) >= abs(ray.z) -> 1
            else -> 2
        }

        // the place on the page of a point of space, as x and y. [to] goes from the eye of
        // the ray to that point
        fun x(to: Exact) = when (axis) {
            0 -> to.y * ray.x - ray.y * to.x
            1 -> to.z * ray.y - ray.z * to.y
            else -> to.x * ray.z - ray.x * to.z
        }

        fun y(to: Exact) = when (axis) {
            0 -> to.z * ray.x - ray.z * to.x
            1 -> to.x * ray.y - ray.x * to.y
            else -> to.y * ray.z - ray.y * to.z
        }
    }

    private fun Vec3.exact() = Exact(x.toDouble(), y.toDouble(), z.toDouble())
}
