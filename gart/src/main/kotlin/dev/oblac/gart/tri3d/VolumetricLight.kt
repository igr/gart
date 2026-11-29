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
import dev.oblac.gart.color.unpremultiply
import dev.oblac.gart.vector.Vec3
import java.util.Random

enum class VolumetricBlend { ADD, SCREEN, REPLACE }
enum class Falloff { NONE, INVERSE, INVERSE_SQUARE }

internal fun falloffFactor(d: Float, falloff: Falloff): Float = when (falloff) {
    Falloff.NONE -> 1f
    Falloff.INVERSE -> 1f / d
    Falloff.INVERSE_SQUARE -> 1f / (d * d)
}

/**
 * Volumetric light: beams from [lights] through the air of a scene, with the shadows of the mesh
 * in them. [render] draws a scene with rays, and [apply] adds the beams to a [ZBuffer].
 *
 * Each camera ray goes from the eye to its hit, or to [maxDistance] when it hits no face. At
 * [samples] points on that part of the ray, a shadow ray tests the path to each light. A point
 * with a clear path adds the [LightSource.color] of the light, scaled by [strength] / [samples]
 * and by [falloff]. [blendMode] puts the sum of a ray on the color of its surface.
 *
 * [ambient] and [background] change [render] only. The same [seed] gives the same picture.
 */
data class VolumetricLight(
    val lights: List<LightSource>,
    val samples: Int = 10,
    val strength: Float = 1.0f,
    val blendMode: VolumetricBlend = VolumetricBlend.ADD,
    val falloff: Falloff = Falloff.INVERSE_SQUARE,
    val maxDistance: Float = 100f,
    val antiAlias: Int = 1,
    val seed: Long = 0L,
    val ambient: Float = 0.1f,
    val background: Int = 0,
) {
    /**
     * Draws [mesh] with rays and with the light of [lights]. It returns a new [Gartvas].
     *
     * A surface gets [ambient] light, plus Lambert light from each of [lights] that it can see,
     * scaled by [strength] and [falloff]. Each face shows from its two sides, so the walls of a
     * room show from inside. [ZBuffer] does not draw them from there.
     *
     * A pixel keeps the alpha of its face or of [background]. The light changes the color only,
     * so a fully clear pixel shows no light. If [antiAlias] is more than 1, each ray of a pixel
     * gets its own surface and its own light. The pixel is the mean of its rays.
     */
    fun render(camera: Camera, mesh: Mesh, width: Int, height: Int): Gartvas {
        val gartvas = Gartvas(Dimension(width, height))
        val gartmap = Gartmap(gartvas)

        val rng = Random(seed)
        val eye = camera.eye
        val tree = MeshTree(mesh)
        val aa = antiAlias.coerceAtLeast(1)
        val invSamples = 1f / samples.coerceAtLeast(1).toFloat()

        for (y in 0 until height) {
            for (x in 0 until width) {
                // the sums are Longs: 255 for each of 9 million rays is more than an Int holds
                var accumR = 0L
                var accumG = 0L
                var accumB = 0L
                var accumA = 0L

                for (aaStep in 0 until aa) {
                    val jx = if (aa == 1) 0.5f else rng.nextFloat()
                    val jy = if (aa == 1) 0.5f else rng.nextFloat()
                    val sx = x + jx
                    val sy = y + jy
                    val rayDir = camera.rayDirection(sx, sy)

                    // Primary rays are uncapped — maxDistance only bounds
                    // the volumetric march when the camera ray misses geometry.
                    // Capping primary rays here would invisibly clip surfaces
                    // ZB still rasterizes, breaking parity between renderers.
                    val hit = tree.firstHit(eye, rayDir)
                    val endT: Float
                    val basePixel: Int
                    if (hit == null) {
                        endT = maxDistance
                        basePixel = background
                    } else {
                        endT = (hit.t - SURFACE_BIAS).coerceAtLeast(0f)
                        val p = eye + rayDir * endT
                        val n = hit.face.normal().normalize()
                        var directR = 0f
                        var directG = 0f
                        var directB = 0f
                        for (light in lights) {
                            val toLight = light.position - p
                            val distToLight = toLight.length()
                            if (distToLight < 1e-5f) continue
                            val lightDir = toLight / distToLight
                            val lambert = n.dot(lightDir).coerceAtLeast(0f)
                            if (lambert == 0f) continue
                            val occluded = tree.isOccluded(p, lightDir, distToLight, epsilon = 1e-6f)
                            if (!occluded) {
                                val w = lambert * falloffFactor(distToLight, falloff) * strength
                                directR += w * red(light.color) / 255f
                                directG += w * green(light.color) / 255f
                                directB += w * blue(light.color) / 255f
                            }
                        }
                        val fa = alpha(hit.face.color)
                        val fr = (ambient + directR).coerceIn(0f, 1f)
                        val fg = (ambient + directG).coerceIn(0f, 1f)
                        val fb = (ambient + directB).coerceIn(0f, 1f)
                        basePixel = argb(
                            fa,
                            (red(hit.face.color) * fr).toInt().coerceIn(0, 255),
                            (green(hit.face.color) * fg).toInt().coerceIn(0, 255),
                            (blue(hit.face.color) * fb).toInt().coerceIn(0, 255),
                        )
                    }

                    // each ray gets its own light. the light changes the color of the ray,
                    // not its alpha
                    var rayPixel = basePixel
                    if (samples > 0 && strength != 0f && endT > 0f) {
                        val vol = marchOnce(eye, rayDir, endT, tree, rng)
                        if (vol.x + vol.y + vol.z > 0f) {
                            val tintR = (vol.x * invSamples).toInt().coerceIn(0, 255)
                            val tintG = (vol.y * invSamples).toInt().coerceIn(0, 255)
                            val tintB = (vol.z * invSamples).toInt().coerceIn(0, 255)
                            rayPixel = blend(basePixel, tintR, tintG, tintB)
                        }
                    }

                    // Skia keeps a pixel premultiplied, so each ray gets that form
                    // before the rays are averaged.
                    val sample = premultiply(rayPixel)
                    accumA += alpha(sample)
                    accumR += red(sample)
                    accumG += green(sample)
                    accumB += blue(sample)
                }

                gartmap.pixels[y * width + x] = mean(accumA, accumR, accumG, accumB, aa)
            }
        }
        gartmap.drawToCanvas()
        return gartvas
    }

    /**
     * Puts the beams on the picture in [zBuffer]. The depth of a pixel gives the end of its camera
     * ray, and the faces of [mesh] make the shadows. The depth does not change.
     *
     * As in [render], a pixel keeps its alpha, so a fully clear pixel shows no light. If
     * [antiAlias] is more than 1, each ray of a pixel gets its own light. All the rays of a pixel
     * use the color of the pixel as their surface.
     */
    fun apply(zBuffer: ZBuffer, camera: Camera, mesh: Mesh) {
        if (samples <= 0 || strength == 0f) return

        val rng = Random(seed)
        val eye = camera.eye
        val tree = MeshTree(mesh)
        val width = zBuffer.width
        val height = zBuffer.height
        val aa = antiAlias.coerceAtLeast(1)
        val invSamples = 1f / samples.toFloat()

        for (y in 0 until height) {
            for (x in 0 until width) {
                val depthIdx = y * width + x
                val storedDepth = zBuffer.depth[depthIdx]
                val stored = zBuffer.gartmap.pixels[depthIdx]
                // the blend needs the color without its alpha in the channels
                val surface = unpremultiply(stored)

                var lit = false
                var accumA = 0L
                var accumR = 0L
                var accumG = 0L
                var accumB = 0L
                for (aaStep in 0 until aa) {
                    val jx = if (aa == 1) 0.5f else rng.nextFloat()
                    val jy = if (aa == 1) 0.5f else rng.nextFloat()
                    val sx = x + jx
                    val sy = y + jy

                    val rayDir = camera.rayDirection(sx, sy)
                    val endT = if (storedDepth >= Float.MAX_VALUE) {
                        maxDistance
                    } else {
                        val hit = camera.unproject(sx, sy, storedDepth)
                        ((hit - eye).length() - SURFACE_BIAS).coerceAtLeast(0f)
                    }
                    // as in render: each ray gets its own light, and the light changes the
                    // color of the pixel, not its alpha
                    var rayPixel = stored
                    if (endT > 0f) {
                        val vol = marchOnce(eye, rayDir, endT, tree, rng)
                        val dark = vol.x + vol.y + vol.z <= 0f
                        if (!dark) {
                            val tintR = (vol.x * invSamples).toInt().coerceIn(0, 255)
                            val tintG = (vol.y * invSamples).toInt().coerceIn(0, 255)
                            val tintB = (vol.z * invSamples).toInt().coerceIn(0, 255)
                            rayPixel = premultiply(blend(surface, tintR, tintG, tintB))
                            lit = true
                        }
                    }
                    accumA += alpha(rayPixel)
                    accumR += red(rayPixel)
                    accumG += green(rayPixel)
                    accumB += blue(rayPixel)
                }

                if (lit) zBuffer.gartmap.pixels[depthIdx] = mean(accumA, accumR, accumG, accumB, aa)
            }
        }
        zBuffer.gartmap.drawToCanvas()
    }

    private fun marchOnce(
        rayOrigin: Vec3,
        rayDir: Vec3,
        endT: Float,
        tree: MeshTree,
        rng: Random,
    ): Vec3 {
        var sumR = 0f
        var sumG = 0f
        var sumB = 0f
        for (s in 1..samples) {
            val tNorm = (s - rng.nextFloat()) / samples
            val t = tNorm * endT
            val p = rayOrigin + rayDir * t

            for (light in lights) {
                val toLight = light.position - p
                val distToLight = toLight.length()
                if (distToLight < 1e-5f) continue

                val lightDir = toLight / distToLight

                // SURFACE_BIAS guarantees `p` is geometrically off every triangle,
                // so we can use a much smaller t-min epsilon than MeshTree's default.
                // Otherwise grazing camera angles produce shadow-ray hits at tiny t
                // that get falsely rejected as self-intersections.
                if (!tree.isOccluded(p, lightDir, distToLight, epsilon = 1e-6f)) {
                    val w = strength * falloffFactor(distToLight, falloff)
                    sumR += w * red(light.color)
                    sumG += w * green(light.color)
                    sumB += w * blue(light.color)
                }
            }
        }
        return Vec3(sumR, sumG, sumB)
    }

    // the color of a pixel from the sums of its rays
    private fun mean(a: Long, r: Long, g: Long, b: Long, rays: Int) =
        argb((a / rays).toInt(), (r / rays).toInt(), (g / rays).toInt(), (b / rays).toInt())

    private fun blend(surface: Int, vR: Int, vG: Int, vB: Int): Int {
        val sA = alpha(surface)
        val sR = red(surface)
        val sG = green(surface)
        val sB = blue(surface)
        return when (blendMode) {
            VolumetricBlend.ADD -> argb(
                sA,
                (sR + vR).coerceAtMost(255),
                (sG + vG).coerceAtMost(255),
                (sB + vB).coerceAtMost(255),
            )
            VolumetricBlend.SCREEN -> argb(
                sA,
                255 - ((255 - sR) * (255 - vR)) / 255,
                255 - ((255 - sG) * (255 - vG)) / 255,
                255 - ((255 - sB) * (255 - vB)) / 255,
            )
            VolumetricBlend.REPLACE -> argb(sA, vR, vG, vB)
        }
    }

    companion object {
        // Pull camera-ray sample range slightly off rasterized surfaces so the
        // last jittered sample can't land on (or numerically inside) the wall
        // the camera ray just hit. That is why the shadow rays can take an
        // epsilon of 1e-6, not the 1e-4 default of MeshTree.isOccluded.
        private const val SURFACE_BIAS = 0.01f
    }
}
