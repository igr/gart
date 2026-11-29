package dev.oblac.gart.tri3d

import dev.oblac.gart.color.Palette
import dev.oblac.gart.math.PIf
import dev.oblac.gart.vector.Vec3
import dev.oblac.gart.vector.vec3
import kotlin.math.cos
import kotlin.math.sin

/**
 * A cube from -1 to 1 on each axis. See [box] for the order of [colors].
 */
fun cube(colors: Palette): Mesh = box(vec3(-1, -1, -1), vec3(1, 1, 1), colors)

/**
 * A box with its sides square to the axes, from the corner [min] to the corner [max].
 * Each side is two triangles.
 *
 * [colors] has one color for each side, in this order: front (the z of [min]), back,
 * left (the x of [min]), right, top (the y of [max]), bottom.
 */
fun box(min: Vec3, max: Vec3, colors: Palette): Mesh {
    val v = arrayOf(
        Vec3(min.x, min.y, min.z), Vec3(max.x, min.y, min.z),
        Vec3(max.x, max.y, min.z), Vec3(min.x, max.y, min.z),
        Vec3(min.x, min.y, max.z), Vec3(max.x, min.y, max.z),
        Vec3(max.x, max.y, max.z), Vec3(min.x, max.y, max.z),
    )

    val faces = listOf(
        // front
        Face(v[0], v[1], v[2], colors[0]),
        Face(v[0], v[2], v[3], colors[0]),
        // back
        Face(v[5], v[4], v[7], colors[1]),
        Face(v[5], v[7], v[6], colors[1]),
        // left
        Face(v[4], v[0], v[3], colors[2]),
        Face(v[4], v[3], v[7], colors[2]),
        // right
        Face(v[1], v[5], v[6], colors[3]),
        Face(v[1], v[6], v[2], colors[3]),
        // top
        Face(v[3], v[2], v[6], colors[4]),
        Face(v[3], v[6], v[7], colors[4]),
        // bottom
        Face(v[4], v[5], v[1], colors[5]),
        Face(v[4], v[1], v[0], colors[5]),
    )

    return Mesh(faces)
}

/**
 * Generates a UV sphere of radius 1, centered at origin.
 *
 * @param stacks  number of horizontal slices (latitude bands)
 * @param slices  number of vertical slices (longitude bands)
 * @param colorFn maps (stack index, slice index) to an ARGB color
 */
fun sphere(stacks: Int, slices: Int, colorFn: (Int, Int) -> Int): Mesh {
    // generate vertex grid: (stacks+1) rows x (slices+1) columns
    val verts = Array(stacks + 1) { i ->
        val phi = PIf * i / stacks   // 0..PI  (north pole to south pole)
        val sp = sin(phi)
        val cp = cos(phi)
        Array(slices + 1) { j ->
            val theta = 2f * PIf * j / slices  // 0..2PI
            Vec3(sp * cos(theta), cp, sp * sin(theta))
        }
    }

    val faces = mutableListOf<Face>()
    for (i in 0 until stacks) {
        for (j in 0 until slices) {
            val color = colorFn(i, j)
            val v00 = verts[i][j]
            val v10 = verts[i + 1][j]
            val v11 = verts[i + 1][j + 1]
            val v01 = verts[i][j + 1]

            // two triangles per quad (skip degenerate caps)
            if (i != 0) {
                faces.add(Face(v00, v10, v01, color))
            }
            if (i != stacks - 1) {
                faces.add(Face(v01, v10, v11, color))
            }
        }
    }
    return Mesh(faces)
}
