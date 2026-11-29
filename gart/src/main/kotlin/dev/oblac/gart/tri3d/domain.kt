package dev.oblac.gart.tri3d

import dev.oblac.gart.vector.Vec3

/**
 * A triangle in 3D space, defined by its three vertices.
 * The winding order (a, b, c) defines the face normal via cross product:
 * normal = (b - a) x (c - a).
 */
data class Face(
    val a: Vec3,
    val b: Vec3,
    val c: Vec3,
    val color: Int,
) {
    /**
     * The normal of the face, `(b - a) x (c - a)`, from the winding order of the corners. It is
     * not a unit vector: its length is twice the area of the face.
     *
     * The math is in doubles. With float math, a thin face far from the origin gets a normal of 0.
     */
    fun normal(): Vec3 {
        val ux = b.x.toDouble() - a.x
        val uy = b.y.toDouble() - a.y
        val uz = b.z.toDouble() - a.z
        val vx = c.x.toDouble() - a.x
        val vy = c.y.toDouble() - a.y
        val vz = c.z.toDouble() - a.z
        return Vec3((uy * vz - uz * vy).toFloat(), (uz * vx - ux * vz).toFloat(), (ux * vy - uy * vx).toFloat())
    }
}

data class Mesh(
    val faces: List<Face>,
)
