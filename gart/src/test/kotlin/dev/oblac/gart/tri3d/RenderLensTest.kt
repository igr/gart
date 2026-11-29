package dev.oblac.gart.tri3d

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.angle.Degrees
import dev.oblac.gart.angle.Radians
import dev.oblac.gart.color.Palette
import dev.oblac.gart.vector.Vec3
import kotlin.math.PI
import kotlin.math.atan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.test.fail

class RenderLensTest {

    private val red = 0xFFFF0000.toInt()
    private val ground = 0xFF202020.toInt()
    private val eyeAtOrigin = CameraPose(Vec3.ZERO)

    // a flat rectangle of two triangles in the plane z = [z]
    private fun wall(x0: Float, x1: Float, y0: Float, y1: Float, z: Float, color: Int = red) = Mesh(
        listOf(
            Face(Vec3(x0, y0, z), Vec3(x1, y0, z), Vec3(x1, y1, z), color),
            Face(Vec3(x0, y0, z), Vec3(x1, y1, z), Vec3(x0, y1, z), color),
        )
    )

    @Test
    fun drawsTheFaceAheadAndTheBackgroundRoundIt() {
        // fov 90 and a wall at z = 2: half of the shorter dimension of the page is 2 wide there, so
        // a wall from -1 to 1 fills the points from -0.5 to 0.5. on an 8 x 4 page that half is
        // 2 px, so x goes from -2 to 2 and y from -1 to 1: the wall is the columns 3..4 and the rows 1..2
        val wall = wall(-1f, 1f, -1f, 1f, z = 2f)

        val px = pixels(Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, wall, 8, 4, ground))

        for (y in 0 until 4) for (x in 0 until 8) {
            val expected = if (x in 3..4 && y in 1..2) red else ground
            assertEquals(expected, px[y * 8 + x], "pixel ($x, $y)")
        }
    }

    @Test
    fun keepsYDownOnThePage() {
        // the wall is only at y from 0.2 to 1, that is the points from 0.1 to 0.5: the rows 4 and 5 of 8
        val wall = wall(-1f, 1f, 0.2f, 1f, z = 2f)

        val px = pixels(Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, wall, 8, 8, ground))

        for (y in 0 until 8) {
            val expected = if (y in 4..5) red else ground
            assertEquals(expected, px[y * 8 + 3], "row $y")
        }
    }

    @Test
    fun putsTheEyeAtThePoseAndTurnsItByYaw() {
        // the same wall, but 2 ahead of an eye at (10, 0, 0) that looks along +x
        val wall = Mesh(
            listOf(
                Face(Vec3(12f, -1f, -1f), Vec3(12f, 1f, -1f), Vec3(12f, 1f, 1f), red),
                Face(Vec3(12f, -1f, -1f), Vec3(12f, 1f, 1f), Vec3(12f, -1f, 1f), red),
            )
        )
        val lens = Lens.pinhole(Degrees(90f))

        val turned = pixels(Scene.renderLens(lens, CameraPose(Vec3(10f, 0f, 0f), yaw = (PI / 2).toFloat()), wall, 8, 8, ground))
        for (y in 0 until 8) for (x in 0 until 8) {
            val expected = if (x in 2..5 && y in 2..5) red else ground
            assertEquals(expected, turned[y * 8 + x], "pixel ($x, $y)")
        }

        // with no yaw the eye looks along +z, and there is nothing there
        val straight = pixels(Scene.renderLens(lens, CameraPose(Vec3(10f, 0f, 0f)), wall, 8, 8, ground))
        assertTrue(straight.all { it == ground })
    }

    @Test
    fun seesBehindTheEyeThroughAStereographicLens() {
        // a large wall behind the eye. with fov 300 a ray looks back when its point is more
        // than 0.268 from the middle of the page. on an 8 x 8 page only the 4 middle pixels are nearer
        val behind = wall(-10f, 10f, -10f, 10f, z = -2f)

        val px = pixels(Scene.renderLens(Lens.stereographic(Degrees(300f)), eyeAtOrigin, behind, 8, 8, ground))
        for (y in 0 until 8) for (x in 0 until 8) {
            val expected = if (x in 3..4 && y in 3..4) ground else red
            assertEquals(expected, px[y * 8 + x], "pixel ($x, $y)")
        }

        // a pinhole cannot look back
        val pinhole = pixels(Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, behind, 8, 8, ground))
        assertTrue(pinhole.all { it == ground })
    }

    @Test
    fun colorsAFaceWithTheShading() {
        val wall = wall(-1f, 1f, -1f, 1f, z = 2f)
        val swapRedAndBlue = Shading { face, _ -> if (face.color == red) 0xFF0000FF.toInt() else face.color }

        val px = pixels(Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, wall, 8, 8, ground, swapRedAndBlue))

        assertEquals(0xFF0000FF.toInt(), px[4 * 8 + 4])
        assertEquals(ground, px[0])
    }

    @Test
    fun aPixelIsTheMeanOfItsRays() {
        // a 2 x 2 page with 2 x 2 rays for each pixel. along x the rays are at -0.75, -0.25, 0.25
        // and 0.75. the wall is from -0.5 to 0 there and covers all of y, so it takes the ray at
        // -0.25 only: two rays of the four in a left pixel, none in a right pixel
        val wall = wall(-1f, 0f, -3f, 3f, z = 2f)

        val px = pixels(Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, wall, 2, 2, ground, ss = 2))

        // red: (2 * 255 + 2 * 32) / 4 = 143. green and blue: (2 * 32) / 4 = 16
        assertEquals(0xFF8F1010.toInt(), px[0], "top left")
        assertEquals(0xFF8F1010.toInt(), px[2], "bottom left")
        assertEquals(ground, px[1], "top right")
        assertEquals(ground, px[3], "bottom right")
    }

    @Test
    fun aPixelWithRaysThatMissIsPartlyClearOnAClearBackground() {
        val wall = wall(-1f, 1f, -1f, 1f, z = 2f)

        val px = pixels(Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, wall, 2, 2, background = 0, ss = 2))

        // one ray of four is red, three are clear: a quarter of the alpha and of the red
        for (i in 0 until 4) assertEquals(0x3F3F0000, px[i], "pixel $i")
    }

    @Test
    fun refusesLessThanOneRayForAPixel() {
        val wall = wall(-1f, 1f, -1f, 1f, z = 2f)
        assertFailsWith<IllegalArgumentException> {
            Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, wall, 2, 2, ground, ss = 0)
        }
    }

    @Test
    fun aMeshOfVerySmallFacesIsStillThere() {
        // a wall from -0.5 to 0.5 at z = 1, cut into 128 x 128 squares. each triangle is very
        // small, and the triangle test of RayMesh must not drop a face for its size
        val n = 128
        val faces = ArrayList<Face>()
        for (i in 0 until n) for (j in 0 until n) {
            val x0 = -0.5f + i / n.toFloat()
            val x1 = -0.5f + (i + 1) / n.toFloat()
            val y0 = -0.5f + j / n.toFloat()
            val y1 = -0.5f + (j + 1) / n.toFloat()
            faces += Face(Vec3(x0, y0, 1f), Vec3(x1, y0, 1f), Vec3(x1, y1, 1f), red)
            faces += Face(Vec3(x0, y0, 1f), Vec3(x1, y1, 1f), Vec3(x0, y1, 1f), red)
        }

        val px = pixels(Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, Mesh(faces), 8, 8, ground))

        // at z = 1 the wall fills the points from -0.5 to 0.5: the columns and rows 2..5
        for (y in 0 until 8) for (x in 0 until 8) {
            val expected = if (x in 2..5 && y in 2..5) red else ground
            assertEquals(expected, px[y * 8 + x], "pixel ($x, $y)")
        }
    }

    @Test
    fun aHalfClearBackgroundIsHalfAsBrightOverBlack() {
        val halfRed = 0x80FF0000.toInt()
        val g = Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, Mesh(emptyList()), 2, 2, background = halfRed)

        // the canvas keeps a color with its alpha already in the channels: 255 * 128 / 255 = 128
        assertEquals(0x80800000.toInt(), pixels(g)[0])

        val black = Gartvas(Dimension(2, 2))
        black.canvas.clear(0xFF000000.toInt())
        black.canvas.drawImage(g.snapshot(), 0f, 0f)
        assertEquals(0xFF800000.toInt(), pixels(black)[0])
    }

    @Test
    fun aHalfClearFaceIsHalfAsBright() {
        val wall = wall(-1f, 1f, -1f, 1f, z = 2f, color = 0x80FF0000.toInt())

        val px = pixels(Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, wall, 8, 8, background = 0))

        assertEquals(0x80800000.toInt(), px[4 * 8 + 4])
        assertEquals(0, px[0])
    }

    @Test
    fun manyRaysForAPixelNeedNoMemoryForEachRay() {
        // 64 x 64 pixels with 182 x 182 rays each is 136 million rays. one int for each ray is
        // 543 MB, more than the heap of the tests
        val g = try {
            Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, Mesh(emptyList()), 64, 64, ground, ss = 182)
        } catch (e: OutOfMemoryError) {
            // junit stops the whole class on this error, so it becomes a plain failure here
            fail("the render kept memory for every ray: $e")
        }

        assertTrue(pixels(g).all { it == ground })
    }

    @Test
    fun theSumOfVeryManyRaysDoesNotOverflow() {
        // one white pixel with 2902 x 2902 rays. 8.4 million rays of 255 are more than an Int holds
        val white = 0xFFFFFFFF.toInt()

        val px = pixels(Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, Mesh(emptyList()), 1, 1, white, ss = 2902))

        assertEquals(white, px[0])
    }

    @Test
    fun aPinholeDrawsWhatTheZBufferDraws() {
        // a turned cube, seen from outside by the camera of the z-buffer and by a pinhole lens
        // at the same eye. half of the page is 32 px and the camera sees tan = (32 / 16) / 4 = 0.5 there
        val cube = Mesh(cube(Palette.of((1..6).map { 0xFF000000.toInt() or (it * 0x282828) }))
            .faces.map { it.rotateY(0.6f).rotateX(0.4f) })
        val camera = Camera(screenCx = 32f, screenCy = 32f, scale = 16f, distance = 4f)

        val raster = Scene.rasterize(camera, cube, 64, 64, ground).gartmap.pixels
        val rays = pixels(Scene.renderLens(Lens.pinhole(Radians(2f * atan(0.5f))), CameraPose(camera.eye), cube, 64, 64, ground))

        val differ = raster.indices.count { raster[it] != rays[it] }
        // both take the color at the middle of a pixel, so only a pixel on an edge can differ
        assertTrue(differ <= 20, "$differ of ${raster.size} pixels differ")
        assertTrue(raster.count { it != ground } > 500, "the cube is on the page")
    }

    // this face is 7071 long and its area is 0.5. the two products for its normal are near
    // 25 million and differ by 1, and a float cannot hold that
    private fun thinFace(color: Int) = Face(Vec3(0f, 0f, 5f), Vec3(5000f, 5001f, 5f), Vec3(4999f, 5000f, 5f), color)

    @Test
    fun givesTheShadingTheNormalOfAThinFaceThatIsFarFromTheOrigin() {
        val normals = mutableListOf<Vec3>()
        val keep = Shading { face, normal ->
            normals += normal
            face.color
        }

        Scene.renderLens(Lens.pinhole(Degrees(90f)), eyeAtOrigin, Mesh(listOf(thinFace(red))), 2, 2, ground, keep)

        assertEquals(listOf(Vec3(0f, 0f, 1f)), normals)
    }

    @Test
    fun diffuseShadingLightsAThinFaceThatIsFarFromTheOrigin() {
        // the eye is 0.01 from the face and its one ray goes to a point inside it. the lamp is
        // on the side of the normal, and strong, so the white face must stay white
        val white = 0xFFFFFFFF.toInt()
        val lamp = Shading.diffuse(LightSource(Vec3(3333f, 3333f, 1005f)), ambient = 0f, strength = 2f)
        val eye = CameraPose(Vec3(2499.75f, 2500.25f, 4.99f))

        val px = pixels(Scene.renderLens(Lens.pinhole(Degrees(0.5f)), eye, Mesh(listOf(thinFace(white))), 1, 1, ground, lamp))

        assertEquals(white, px[0])
    }

    private fun pixels(g: Gartvas): IntArray = Gartmap(g).use { it.pixels.copyOf() }
}
