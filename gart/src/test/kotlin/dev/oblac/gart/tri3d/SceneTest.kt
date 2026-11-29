package dev.oblac.gart.tri3d

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.argb
import dev.oblac.gart.vector.Vec3
import kotlin.test.Test
import kotlin.test.assertEquals

class SceneTest {

    @Test
    fun renderVolumetricDelegatesToVolumetricLight() {
        val cam = Camera(screenCx = 8f, screenCy = 8f, scale = 4f, distance = 4f)
        val mesh = Mesh(emptyList())
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -10f))),
            samples = 4,
            seed = 99L,
            background = argb(255, 11, 22, 33),
        )

        val direct = vl.render(cam, mesh, 16, 16)
        val viaScene = Scene.renderVolumetric(cam, mesh, 16, 16, vl)

        val gmA = Gartmap(direct)
        val gmB = Gartmap(viaScene)
        for (y in 0 until 16) for (x in 0 until 16) {
            assertEquals(gmA.pixels[y * 16 + x], gmB.pixels[y * 16 + x], "differ at ($x,$y)")
        }
    }

    // a triangle at z = 1 that covers the middle of a 16 x 16 page and looks at the camera
    private val camera = Camera(screenCx = 8f, screenCy = 8f, scale = 4f, distance = 4f)
    private fun triangle(color: Int) = Mesh(listOf(Face(Vec3(-1f, -1f, 1f), Vec3(1f, -1f, 1f), Vec3(0f, 1f, 1f), color)))

    @Test
    fun rasterizeKeepsAHalfClearColorWithItsAlphaInTheChannels() {
        // the canvas keeps a color in that form, so the z-buffer does too: 255 * 128 / 255 = 128
        val zb = Scene.rasterize(camera, triangle(argb(128, 255, 0, 0)), 16, 16, background = argb(128, 0, 0, 255))

        assertEquals(argb(128, 128, 0, 0), zb.gartmap.pixels[8 * 16 + 8], "face")
        assertEquals(argb(128, 0, 0, 128), zb.gartmap.pixels[0], "background")
    }

    @Test
    fun renderDrawsAHalfClearFaceHalfAsBrightOverBlack() {
        val page = Gartvas(Dimension(16, 16))
        page.canvas.clear(argb(255, 0, 0, 0))

        Scene.render(page.canvas, camera, triangle(argb(128, 255, 0, 0)), 16, 16)

        assertEquals(argb(255, 128, 0, 0), Gartmap(page).pixels[8 * 16 + 8])
    }

    @Test
    fun rasterizeKeepsAnOpaqueColorAsItIs() {
        val zb = Scene.rasterize(camera, triangle(argb(255, 200, 100, 50)), 16, 16, background = argb(255, 1, 2, 3))

        assertEquals(argb(255, 200, 100, 50), zb.gartmap.pixels[8 * 16 + 8], "face")
        assertEquals(argb(255, 1, 2, 3), zb.gartmap.pixels[0], "background")
    }
}
