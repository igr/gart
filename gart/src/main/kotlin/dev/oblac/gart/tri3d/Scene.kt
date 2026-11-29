package dev.oblac.gart.tri3d

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.alpha
import dev.oblac.gart.color.argb
import dev.oblac.gart.color.blue
import dev.oblac.gart.color.green
import dev.oblac.gart.color.premultiply
import dev.oblac.gart.color.red
import dev.oblac.gart.util.parallelForRows
import dev.oblac.gart.vector.Vec3
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Point

object Scene {

    /**
     * Rasterizes [mesh] into a fresh [ZBuffer] using a per-pixel z-buffer for
     * accurate depth testing. Returns the buffer so callers can run further
     * passes (e.g. [VolumetricLight]) before drawing it out.
     *
     * @param screenWidth  pixel width of the render target
     * @param screenHeight pixel height of the render target
     * @param background   background color (ARGB), default is transparent
     * @param shading      shading function for face colors, default is flat
     */
    fun rasterize(
        camera: Camera,
        mesh: Mesh,
        screenWidth: Int,
        screenHeight: Int,
        background: Int = 0,
        shading: Shading = Shading.flat,
    ): ZBuffer {
        val zBuffer = ZBuffer(screenWidth, screenHeight, shading)
        zBuffer.clear(background)
        zBuffer.rasterize(camera, mesh)
        return zBuffer
    }

    /**
     * Renders a mesh straight to [canvas]. Equivalent to
     * [rasterize] followed by [ZBuffer.drawTo].
     */
    fun render(
        canvas: Canvas,
        camera: Camera,
        mesh: Mesh,
        screenWidth: Int,
        screenHeight: Int,
        background: Int = 0,
        shading: Shading = Shading.flat,
    ) {
        rasterize(camera, mesh, screenWidth, screenHeight, background, shading).drawTo(canvas)
    }

    /**
     * Renders [mesh] using [vl] as a standalone volumetric renderer (no
     * pre-rasterized z-buffer). Pure delegation to [VolumetricLight.render]
     * so call sites read parallel to [rasterize] / [render].
     */
    fun renderVolumetric(
        camera: Camera,
        mesh: Mesh,
        screenWidth: Int,
        screenHeight: Int,
        vl: VolumetricLight,
    ): dev.oblac.gart.Gartvas = vl.render(camera, mesh, screenWidth, screenHeight)

    /**
     * Draws [mesh] through [lens] with rays. The eye is at the position of [pose], and it looks in
     * the direction of [pose]. With [Camera], the eye is `distance` behind that position.
     *
     * The mesh stays in world space. Do not move it with [CameraPose.toCameraSpace].
     *
     * It is for a view that [render] cannot draw: a lens that sees 180 degrees or more, or an eye
     * inside the mesh. A face shows from its two sides, as in [renderVolumetric].
     *
     * @param background the color of a ray that hits no face. The background and the face colors
     *                   can be clear or half clear.
     * @param shading    the shading of the face colors, flat by default
     * @param ss         the number of rays along each side of a pixel, 1 or more. A pixel is the
     *                   mean of its ss x ss rays. One ray gives hard edges with steps.
     */
    fun renderLens(
        lens: Lens,
        pose: CameraPose,
        mesh: Mesh,
        screenWidth: Int,
        screenHeight: Int,
        background: Int = 0,
        shading: Shading = Shading.flat,
        ss: Int = 1,
    ): Gartvas {
        require(ss >= 1) { "a pixel needs one ray or more, not $ss" }
        // the canvas keeps a color with its alpha already in the channels, so the colors get
        // that form before the rays are mixed
        val ground = premultiply(background)
        val tree = MeshTree(Mesh(mesh.faces.map { it.copy(color = premultiply(shading.color(it, it.normal()))) }))
        val right = pose.toWorldDirection(Vec3(1f, 0f, 0f))
        val down = pose.toWorldDirection(Vec3(0f, 1f, 0f))
        val ahead = pose.toWorldDirection(Vec3(0f, 0f, 1f))
        // the rays lie on a grid of ss x ss in each pixel. w and h are the size of that grid
        val w = screenWidth * ss
        val h = screenHeight * ss
        val half = minOf(w, h) / 2f
        // the count and the sums are Longs: 255 for each of 3000 x 3000 rays is more than an Int holds
        val n = ss.toLong() * ss

        val gartvas = Gartvas(Dimension(screenWidth, screenHeight))
        Gartmap(gartvas).use { pixels ->
            parallelForRows(screenHeight) { y0, y1 ->
                for (y in y0 until y1) for (x in 0 until screenWidth) {
                    // the mean color of the rays of this pixel, each channel on its own
                    var a = 0L
                    var r = 0L
                    var g = 0L
                    var b = 0L
                    for (sy in y * ss until (y + 1) * ss) for (sx in x * ss until (x + 1) * ss) {
                        val ray = lens.ray(Point((sx + 0.5f - w / 2f) / half, (sy + 0.5f - h / 2f) / half))
                        val hit = tree.firstHit(pose.position, right * ray.x + down * ray.y + ahead * ray.z)
                        val c = hit?.face?.color ?: ground
                        a += alpha(c)
                        r += red(c)
                        g += green(c)
                        b += blue(c)
                    }
                    pixels[x, y] = argb((a / n).toInt(), (r / n).toInt(), (g / n).toInt(), (b / n).toInt())
                }
            }
            pixels.drawToCanvas()
        }
        return gartvas
    }
}
