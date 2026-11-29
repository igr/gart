package dev.oblac.gart.tri3d

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.premultiply
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image

/**
 * Per-pixel depth buffer for accurate triangle visibility.
 *
 * Unlike the painter's algorithm, a z-buffer correctly handles
 * intersecting triangles and complex depth orderings.
 *
 * A background or a face can be half clear. The buffer keeps each color as
 * the canvas does, with its alpha already in the channels.
 *
 * Usage:
 * ```
 * val zb = ZBuffer(width, height)
 * zb.clear()
 * zb.rasterize(camera, mesh)
 * zb.drawTo(canvas, x, y)
 * ```
 */
class ZBuffer(val width: Int, val height: Int, private val shading: Shading = Shading.flat) {

    internal val depth = FloatArray(width * height)
    internal val gartvas = Gartvas(Dimension(width, height))
    internal val gartmap = Gartmap(gartvas)

    /**
     * Clears the buffer. It sets each depth to [Float.MAX_VALUE] and each color to [background].
     */
    fun clear(background: Int = 0) {
        depth.fill(Float.MAX_VALUE)
        gartmap.fill(premultiply(background))
    }

    /**
     * Rasterizes all front-facing triangles from [mesh] into the buffer.
     */
    fun rasterize(camera: Camera, mesh: Mesh) {
        for (face in mesh.faces) {
            if (!camera.isFrontFacing(face)) continue
            rasterizeFace(camera, face)
        }
    }

    private fun rasterizeFace(camera: Camera, face: Face) {
        val pa = camera.project(face.a)
        val pb = camera.project(face.b)
        val pc = camera.project(face.c)

        val za = camera.depth(face.a)
        val zb = camera.depth(face.b)
        val zc = camera.depth(face.c)
        // Perspective-correct depth interpolation interpolates 1/z linearly in
        // screen space, then inverts. Linear z-interp would overestimate depth
        // (AM-HM) and place the unprojected hit slightly behind the triangle.
        val invZa = 1f / za
        val invZb = 1f / zb
        val invZc = 1f / zc

        val faceColor = premultiply(shading.color(face, face.normal()))

        // bounding box, clipped to screen
        val minX = maxOf(0, minOf(pa.x, pb.x, pc.x).toInt())
        val maxX = minOf(width - 1, maxOf(pa.x, pb.x, pc.x).toInt())
        val minY = maxOf(0, minOf(pa.y, pb.y, pc.y).toInt())
        val maxY = minOf(height - 1, maxOf(pa.y, pb.y, pc.y).toInt())

        if (minX > maxX || minY > maxY) return

        // edge function coefficients for barycentric coordinates
        val dx0 = pb.x - pa.x; val dy0 = pb.y - pa.y
        val dx1 = pc.x - pa.x; val dy1 = pc.y - pa.y
        val area = dx0 * dy1 - dx1 * dy0
        if (area == 0f) return  // degenerate triangle
        val invArea = 1f / area

        for (y in minY..maxY) {
            for (x in minX..maxX) {
                val px = x + 0.5f
                val py = y + 0.5f

                // barycentric coordinates via edge functions
                val ex = px - pa.x
                val ey = py - pa.y
                val w1 = (ex * dy1 - dx1 * ey) * invArea
                val w2 = (dx0 * ey - ex * dy0) * invArea
                val w0 = 1f - w1 - w2

                if (w0 < 0f || w1 < 0f || w2 < 0f) continue

                // perspective-correct depth: interp 1/z, then invert
                val invZ = w0 * invZa + w1 * invZb + w2 * invZc
                val z = 1f / invZ
                val idx = y * width + x

                if (z < depth[idx]) {
                    depth[idx] = z
                    gartmap[idx] = faceColor
                }
            }
        }
    }

    /**
     * Creates an [Image] from the color buffer.
     */
    fun toImage(): Image {
        return gartmap.image()
    }

    /**
     * Draws the z-buffer result onto [canvas] at the given position.
     */
    fun drawTo(canvas: Canvas, x: Float = 0f, y: Float = 0f) {
        canvas.drawImage(toImage(), x, y)
    }
}
