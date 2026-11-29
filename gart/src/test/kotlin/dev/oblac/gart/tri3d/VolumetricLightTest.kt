package dev.oblac.gart.tri3d

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.argb
import dev.oblac.gart.vector.Vec3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class VolumetricLightTest {

    private fun emptyMesh() = Mesh(emptyList())

    private fun freshZBuffer(w: Int = 16, h: Int = 16, fill: Int = argb(255, 32, 32, 32)): ZBuffer {
        val zb = ZBuffer(w, h)
        zb.clear(fill)
        return zb
    }

    private fun sampleColor(zb: ZBuffer, x: Int, y: Int): Int {
        // gartmap is package-internal (see Task 4): same package, direct ARGB read.
        return zb.gartmap.pixels[y * zb.width + x]
    }

    @Test
    fun zeroSamplesIsNoOp() {
        val zb = freshZBuffer()
        val before = sampleColor(zb, 8, 8)

        VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -10f))),
            samples = 0,
        ).apply(zb, defaultCamera(), emptyMesh())

        assertEquals(before, sampleColor(zb, 8, 8))
    }

    @Test
    fun zeroStrengthIsNoOp() {
        val zb = freshZBuffer()
        val before = sampleColor(zb, 8, 8)

        VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -10f))),
            samples = 8,
            strength = 0f,
        ).apply(zb, defaultCamera(), emptyMesh())

        assertEquals(before, sampleColor(zb, 8, 8))
    }

    @Test
    fun emptyMeshWithReplaceProducesUniformHaze() {
        // No occluders + REPLACE + NONE falloff => every pixel gets the same color
        val zb = freshZBuffer()
        VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -10f), argb(255, 200, 200, 200))),
            samples = 4,
            strength = 1f,
            blendMode = VolumetricBlend.REPLACE,
            falloff = Falloff.NONE,
            maxDistance = 10f,
            seed = 42L,
        ).apply(zb, defaultCamera(), emptyMesh())

        val a = sampleColor(zb, 0, 0)
        val b = sampleColor(zb, 8, 8)
        val c = sampleColor(zb, 15, 15)
        assertEquals(a, b)
        assertEquals(b, c)
        assertNotEquals(argb(255, 32, 32, 32), a)
    }

    @Test
    fun addBlendBrightensPixels() {
        val baseFill = argb(255, 10, 10, 10)
        val zb = freshZBuffer(fill = baseFill)
        VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -10f), argb(255, 100, 100, 100))),
            samples = 4,
            strength = 1f,
            blendMode = VolumetricBlend.ADD,
            falloff = Falloff.NONE,
            maxDistance = 10f,
            seed = 7L,
        ).apply(zb, defaultCamera(), emptyMesh())

        val after = sampleColor(zb, 8, 8)
        assertTrue(red(after) >= red(baseFill))
        assertTrue(green(after) >= green(baseFill))
        assertTrue(blue(after) >= blue(baseFill))
        assertNotEquals(baseFill, after)
    }

    @Test
    fun deterministicWithSameSeed() {
        val zb1 = freshZBuffer()
        val zb2 = freshZBuffer()
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(2f, -1f, -10f))),
            samples = 6,
            seed = 12345L,
        )
        val cam = defaultCamera()
        vl.apply(zb1, cam, emptyMesh())
        vl.apply(zb2, cam, emptyMesh())

        for (y in 0 until 16) for (x in 0 until 16) {
            assertEquals(sampleColor(zb1, x, y), sampleColor(zb2, x, y), "differ at ($x,$y)")
        }
    }

    @Test
    fun renderEmptyMeshSamplesZeroProducesBackgroundOnly() {
        val bg = argb(255, 50, 60, 70)
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -10f))),
            samples = 0,
            background = bg,
        )
        val gv = vl.render(defaultCamera(), emptyMesh(), width = 16, height = 16)

        val gm = Gartmap(gv)
        for (y in 0 until 16) for (x in 0 until 16) {
            assertEquals(bg, gm.pixels[y * 16 + x], "differ at ($x,$y)")
        }
    }

    @Test
    fun renderReturnsGartvasOfRequestedSize() {
        val vl = VolumetricLight(lights = listOf(LightSource(Vec3(0f, 0f, -10f))), samples = 0)
        val gv = vl.render(defaultCamera(), emptyMesh(), width = 32, height = 24)
        assertEquals(32, gv.d.w)
        assertEquals(24, gv.d.h)
    }

    @Test
    fun renderAmbientFloorAppliesToHitFace() {
        // No volumetric (samples = 0), no direct light contribution (strength = 0)
        // => hit pixel = face.color * ambient.
        val faceColor = argb(255, 200, 100, 50)
        val mesh = Mesh(listOf(frontTriangle(faceColor)))
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -4f))),
            samples = 0,
            strength = 0f,
            ambient = 0.5f,
            background = argb(255, 0, 0, 0),
        )
        val gv = vl.render(defaultCamera(), mesh, 16, 16)
        val gm = Gartmap(gv)

        val center = gm.pixels[8 * 16 + 8]
        assertEquals(100, red(center))   // 200 * 0.5
        assertEquals(50, green(center))  // 100 * 0.5
        assertEquals(25, blue(center))   //  50 * 0.5
    }

    @Test
    fun renderDirectIlluminationHitsAtNormal() {
        // Light placed at the camera eye, in line with the surface normal.
        // ambient = 0, NONE falloff, strength = 1 => hit pixel ≈ face.color * dot(n, lightDir).
        // Surface at z=1, eye at z=-4 => P ≈ (0,0,1), toLight = (0,0,-5), lightDir = (0,0,-1).
        // Face normal normalized = (0,0,-1). Dot = 1. So pixel == face.color.
        val faceColor = argb(255, 120, 200, 80)
        val mesh = Mesh(listOf(frontTriangle(faceColor)))
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -4f))),
            samples = 0,
            strength = 1f,
            ambient = 0f,
            falloff = Falloff.NONE,
            background = argb(255, 0, 0, 0),
        )
        val gv = vl.render(defaultCamera(), mesh, 16, 16)
        val gm = Gartmap(gv)

        val center = gm.pixels[8 * 16 + 8]
        assertNear(120, red(center), 2)
        assertNear(200, green(center), 2)
        assertNear(80, blue(center), 2)
    }

    @Test
    fun renderShadowZeroesDirectLeavesAmbient() {
        // Two walls: near (z=1) and far (z=5). Light is *behind* the far wall (z=10),
        // so the shadow ray from the near hit toward the light is occluded by the far wall.
        // ambient = 0.4 => near-wall pixel should be face.color * 0.4 (direct zeroed).
        val nearColor = argb(255, 240, 240, 240)
        val farColor = argb(255, 10, 10, 10)
        val near = frontWall(z = 1f, color = nearColor)
        val far = frontWall(z = 5f, color = farColor)
        val mesh = Mesh(near.faces + far.faces)

        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, 10f))),
            samples = 0,
            strength = 5f,
            ambient = 0.4f,
            falloff = Falloff.NONE,
            background = argb(255, 0, 0, 0),
        )
        val gv = vl.render(defaultCamera(), mesh, 16, 16)
        val gm = Gartmap(gv)

        val center = gm.pixels[8 * 16 + 8]
        // 240 * 0.4 = 96
        assertNear(96, red(center), 2)
        assertNear(96, green(center), 2)
        assertNear(96, blue(center), 2)
    }

    @Test
    fun renderMissedPixelEqualsBackground() {
        val mesh = Mesh(listOf(frontTriangle(argb(255, 255, 255, 255))))
        val bg = argb(255, 7, 8, 9)
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -4f))),
            samples = 0,
            ambient = 1f,
            background = bg,
        )
        val gv = vl.render(defaultCamera(), mesh, 16, 16)
        val gm = Gartmap(gv)

        // Corners are well outside the small triangle's screen-space footprint.
        assertEquals(bg, gm.pixels[0])
        assertEquals(bg, gm.pixels[15])
        assertEquals(bg, gm.pixels[15 * 16])
        assertEquals(bg, gm.pixels[15 * 16 + 15])
    }

    @Test
    fun renderEmptyMeshUniformHazeMatchesApply() {
        // Empty mesh + REPLACE + NONE falloff: every pixel of render(...) gets the
        // same color, just like the existing zero-mesh apply test.
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -10f), argb(255, 200, 200, 200))),
            samples = 4,
            strength = 1f,
            blendMode = VolumetricBlend.REPLACE,
            falloff = Falloff.NONE,
            maxDistance = 10f,
            seed = 42L,
            background = argb(255, 32, 32, 32),
        )
        val gv = vl.render(defaultCamera(), emptyMesh(), 16, 16)
        val gm = Gartmap(gv)

        val a = gm.pixels[0]
        val b = gm.pixels[8 * 16 + 8]
        val c = gm.pixels[15 * 16 + 15]
        assertEquals(a, b)
        assertEquals(b, c)
        assertNotEquals(argb(255, 32, 32, 32), a)
    }

    @Test
    fun renderDeterministicWithSameSeed() {
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(2f, -1f, -10f))),
            samples = 6,
            seed = 12345L,
            background = argb(255, 16, 16, 16),
        )
        val cam = defaultCamera()
        val gv1 = vl.render(cam, emptyMesh(), 16, 16)
        val gv2 = vl.render(cam, emptyMesh(), 16, 16)
        val gm1 = Gartmap(gv1)
        val gm2 = Gartmap(gv2)

        for (y in 0 until 16) for (x in 0 until 16) {
            assertEquals(gm1.pixels[y * 16 + x], gm2.pixels[y * 16 + x], "differ at ($x,$y)")
        }
    }

    @Test
    fun renderShowsGeometryFartherThanMaxDistance() {
        // A wall at z=15 → distance from eye (z=-4) is 19. maxDistance=5 sets
        // the volumetric march bound but must NOT clip primary-ray geometry.
        // With ambient=1, strength=0, the lit center pixel should equal the
        // wall color, not the background.
        val wallColor = argb(255, 240, 240, 240)
        val mesh = frontWall(z = 15f, color = wallColor)
        val bg = argb(255, 0, 0, 0)
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -4f))),
            samples = 0,
            strength = 0f,
            ambient = 1f,
            maxDistance = 5f,
            background = bg,
        )
        val gv = vl.render(defaultCamera(), mesh, 16, 16)
        val gm = Gartmap(gv)

        val center = gm.pixels[8 * 16 + 8]
        assertNear(240, red(center), 2)
        assertNear(240, green(center), 2)
        assertNear(240, blue(center), 2)
    }

    @Test
    fun renderAmbientOnlyUnaffectedByZeroVolumetric() {
        // With samples = 0 and strength = 0, the volumetric march contributes
        // nothing — Task 4's ambient-floor result must still hold after Task 5
        // wires the march in.
        val faceColor = argb(255, 200, 100, 50)
        val mesh = Mesh(listOf(frontTriangle(faceColor)))
        val vl = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -4f))),
            samples = 0,
            strength = 0f,
            ambient = 0.5f,
            background = argb(255, 0, 0, 0),
        )
        val gv = vl.render(defaultCamera(), mesh, 16, 16)
        val gm = Gartmap(gv)

        val center = gm.pixels[8 * 16 + 8]
        assertEquals(100, red(center))
        assertEquals(50, green(center))
        assertEquals(25, blue(center))
    }

    @Test
    fun renderPerLightColorTintsSurfaceIndependently() {
        // Two coincident lights at z=-4: one pure red, one pure green. The
        // white face under each Lambert contribution should pick up both
        // channels independently (with no cross-channel bleed).
        // strength=0.5, NONE falloff, ambient=0, lambert=1:
        //   directR = 0.5 * 255/255 = 0.5 (from red light)
        //   directG = 0.5 * 255/255 = 0.5 (from green light)
        //   directB = 0
        //   pixel = face * (0.5, 0.5, 0) = (128, 128, 0)
        val mesh = Mesh(listOf(frontTriangle(argb(255, 255, 255, 255))))
        val pos = Vec3(0f, 0f, -4f)
        val gv = VolumetricLight(
            lights = listOf(
                LightSource(pos, argb(255, 255, 0, 0)),
                LightSource(pos, argb(255, 0, 255, 0)),
            ),
            samples = 0,
            strength = 0.5f,
            ambient = 0f,
            falloff = Falloff.NONE,
            background = argb(255, 0, 0, 0),
        ).render(defaultCamera(), mesh, 16, 16)
        val center = Gartmap(gv).pixels[8 * 16 + 8]

        assertNear(128, red(center), 2)   // 255 * 0.5
        assertNear(128, green(center), 2) // 255 * 0.5
        assertEquals(0, blue(center))     // no blue light
    }

    @Test
    fun renderTwoLightsSumDirectIllumination() {
        // Two coincident lights at z=-4 should double the Lambert term vs one
        // light at the same position. strength=0.3, NONE falloff, ambient=0:
        //   1 light  => face * 0.3
        //   2 lights => face * 0.6
        val faceColor = argb(255, 200, 100, 50)
        val mesh = Mesh(listOf(frontTriangle(faceColor)))
        val pos = Vec3(0f, 0f, -4f)
        fun render(lights: List<LightSource>): Int {
            val gv = VolumetricLight(
                lights = lights,
                samples = 0,
                strength = 0.3f,
                ambient = 0f,
                falloff = Falloff.NONE,
                background = argb(255, 0, 0, 0),
            ).render(defaultCamera(), mesh, 16, 16)
            return Gartmap(gv).pixels[8 * 16 + 8]
        }
        val one = render(listOf(LightSource(pos)))
        val two = render(listOf(LightSource(pos), LightSource(pos)))

        assertNear(60, red(one), 2)
        assertNear(30, green(one), 2)
        assertNear(15, blue(one), 2)

        assertNear(120, red(two), 2)
        assertNear(60, green(two), 2)
        assertNear(30, blue(two), 2)
    }

    // --- helpers --------------------------------------------------------------

    @Test
    fun renderDrawsAWallOfVerySmallFaces() {
        // a white wall from -0.5 to 0.5 at z = 0, cut into 128 x 128 squares. twice the area of
        // a triangle is 6e-5, and the triangle test must not drop a face for its size
        val n = 128
        val white = argb(255, 255, 255, 255)
        val faces = ArrayList<Face>()
        for (i in 0 until n) for (j in 0 until n) {
            val x0 = -0.5f + i / n.toFloat()
            val x1 = -0.5f + (i + 1) / n.toFloat()
            val y0 = -0.5f + j / n.toFloat()
            val y1 = -0.5f + (j + 1) / n.toFloat()
            faces += Face(Vec3(x0, y0, 0f), Vec3(x1, y0, 0f), Vec3(x1, y1, 0f), white)
            faces += Face(Vec3(x0, y0, 0f), Vec3(x1, y1, 0f), Vec3(x0, y1, 0f), white)
        }
        val background = argb(255, 0, 0, 128)

        val gv = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -3f))),
            samples = 0,
            ambient = 0.5f,
            background = background,
        ).render(defaultCamera(), Mesh(faces), 16, 16)

        val gm = Gartmap(gv)
        // the wall is 4 px wide round the middle of the 16 x 16 page
        assertNotEquals(background, gm.pixels[8 * 16 + 8], "the wall is in the middle of the page")
        assertEquals(background, gm.pixels[0], "the corner sees past the wall")
    }

    @Test
    fun renderDrawsAHalfClearBackgroundHalfAsBrightOverBlack() {
        val gv = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -10f))),
            samples = 0,
            background = argb(128, 255, 0, 0),
        ).render(defaultCamera(), emptyMesh(), 16, 16)

        // 255 * 128 / 255 = 128 of red over black
        assertEquals(argb(255, 128, 0, 0), overBlack(gv)[8 * 16 + 8])
    }

    @Test
    fun renderDrawsAHalfClearFaceHalfAsBrightOverBlack() {
        // ambient 1 and no direct light: the face keeps its own color
        val mesh = Mesh(listOf(frontTriangle(argb(128, 255, 0, 0))))
        val gv = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -4f))),
            samples = 0,
            strength = 0f,
            ambient = 1f,
            background = 0,
        ).render(defaultCamera(), mesh, 16, 16)

        assertEquals(argb(255, 128, 0, 0), overBlack(gv)[8 * 16 + 8])
    }

    @Test
    fun renderKeepsALitHalfClearBackgroundHalfClear() {
        // a strong red light in front of a ground of half-clear black. the light makes the color
        // of the ground full red, and the ground stays half clear: 255 * 128 / 255 = 128 over black
        for (mode in VolumetricBlend.entries) {
            val gv = VolumetricLight(
                lights = listOf(LightSource(Vec3(0f, 0f, 0f), color = argb(255, 255, 0, 0))),
                samples = 8,
                strength = 2f,
                blendMode = mode,
                falloff = Falloff.NONE,
                background = argb(128, 0, 0, 0),
            ).render(defaultCamera(), emptyMesh(), 16, 16)

            assertEquals(argb(128, 128, 0, 0), Gartmap(gv).pixels[8 * 16 + 8], "pixel, blend $mode")
            assertEquals(argb(255, 128, 0, 0), overBlack(gv)[8 * 16 + 8], "over black, blend $mode")
        }
    }

    @Test
    fun renderKeepsALitHalfClearFaceHalfClear() {
        // the same light on a half-clear black face. ambient 1 keeps the color of the face
        val mesh = Mesh(listOf(frontTriangle(argb(128, 0, 0, 0))))
        val gv = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, -2f), color = argb(255, 255, 0, 0))),
            samples = 8,
            strength = 2f,
            ambient = 1f,
            falloff = Falloff.NONE,
            background = argb(255, 0, 0, 0),
        ).render(defaultCamera(), mesh, 16, 16)

        assertEquals(argb(255, 128, 0, 0), overBlack(gv)[8 * 16 + 8])
    }

    @Test
    fun applyKeepsALitHalfClearBackgroundHalfClear() {
        // the same light and ground as for render, through the z-buffer. the two give one answer
        for (mode in VolumetricBlend.entries) {
            val zb = freshZBuffer(fill = argb(128, 0, 0, 0))
            VolumetricLight(
                lights = listOf(LightSource(Vec3(0f, 0f, 0f), color = argb(255, 255, 0, 0))),
                samples = 8,
                strength = 2f,
                blendMode = mode,
                falloff = Falloff.NONE,
            ).apply(zb, defaultCamera(), emptyMesh())

            assertEquals(argb(128, 128, 0, 0), sampleColor(zb, 8, 8), "pixel, blend $mode")
            val page = Gartvas(Dimension(16, 16))
            page.canvas.clear(argb(255, 0, 0, 0))
            zb.drawTo(page.canvas)
            assertEquals(argb(255, 128, 0, 0), Gartmap(page).pixels[8 * 16 + 8], "over black, blend $mode")
        }
    }

    @Test
    fun renderLightsAThinFaceThatIsFarFromTheOrigin() {
        // the middle of pixel (8, 8) is on the axis of this camera, and its ray goes exactly to
        // the first corner of the face. the winding turns the normal to the eye, and the strong
        // lamp is on that side, so the white face must stay white
        val camera = Camera(screenCx = 8.5f, screenCy = 8.5f, scale = 4f, distance = 4f)
        val white = argb(255, 255, 255, 255)
        val thin = Face(Vec3(0f, 0f, 5f), Vec3(4999f, 5000f, 5f), Vec3(5000f, 5001f, 5f), white)

        val gv = VolumetricLight(
            lights = listOf(LightSource(Vec3(0f, 0f, 0f))),
            samples = 0,
            strength = 2f,
            falloff = Falloff.NONE,
            background = argb(255, 0, 0, 0),
        ).render(camera, Mesh(listOf(thin)), 16, 16)

        assertEquals(white, Gartmap(gv).pixels[8 * 16 + 8])
    }

    @Test
    fun renderKeepsTheLightOfTheOpenRaysOffTheCoveredRays() {
        // 64 rays in each pixel. the black wall covers the left part of the middle pixel and
        // hides the red lamp from the eye side. so a ray that hits the wall gets no light, and a
        // ray that passes it goes into the light, but ends on a ground that is fully clear
        val gv = lampBehindAWallEdge(background = 0).render(defaultCamera(), wallToTheLeft(), 16, 16)

        val pixel = Gartmap(gv).pixels[8 * 16 + 8]
        assertTrue(alpha(pixel) in 1..254, "the edge pixel is half covered: alpha ${alpha(pixel)}")
        assertEquals(0, red(pixel), "red on the edge pixel")
        assertEquals(argb(255, 0, 0, 0), overBlack(gv)[8 * 16 + 8])
    }

    @Test
    fun renderGivesEachRayOfAPixelItsOwnLight() {
        // the same wall and lamp, on a black ground. a ray in the light is full red and a ray
        // on the wall is black, so the red of the edge pixel is the part of its rays that pass
        // the wall. the alpha of the same pixel on a clear ground is the part that hit it
        val light = lampBehindAWallEdge(background = argb(255, 0, 0, 0))
        val covered = alpha(Gartmap(lampBehindAWallEdge(background = 0).render(defaultCamera(), wallToTheLeft(), 16, 16)).pixels[8 * 16 + 8])

        val pixel = Gartmap(light.render(defaultCamera(), wallToTheLeft(), 16, 16)).pixels[8 * 16 + 8]

        assertEquals(255, alpha(pixel))
        // each of the two parts is cut to a whole number, so the sum can be 1 under 255
        assertTrue(red(pixel) + covered in 254..255, "red ${red(pixel)} and covered $covered")
        assertEquals(0, green(pixel))
        assertEquals(0, blue(pixel))
    }

    @Test
    fun applyGivesThePictureOfRenderOnAnEmptySceneWithManyRaysInAPixel() {
        // with no mesh the two have the same rays and the same ground. the lamp is in the view,
        // so near it some of the 16 rays of a pixel get more light than a channel holds
        val ground = argb(255, 32, 32, 32)
        for (mode in VolumetricBlend.entries) {
            val vl = VolumetricLight(
                lights = listOf(LightSource(Vec3(0.3f, 0.2f, 1f), color = argb(255, 255, 0, 0))),
                samples = 4,
                blendMode = mode,
                maxDistance = 10f,
                antiAlias = 16,
                seed = 7L,
                background = ground,
            )
            val rendered = Gartmap(vl.render(defaultCamera(), emptyMesh(), 16, 16)).pixels
            val zb = freshZBuffer(fill = ground)

            vl.apply(zb, defaultCamera(), emptyMesh())

            val differ = rendered.indices.count { rendered[it] != zb.gartmap.pixels[it] }
            assertEquals(0, differ, "pixels that differ, blend $mode")
            assertTrue(rendered.count { it != ground } > 100, "the light is on the page, blend $mode")
        }
    }

    @Test
    fun renderTakesTheMeanOfMoreRaysThanAnIntSumHolds() {
        // 255 for each of these rays is one step past the largest Int
        val white = argb(255, 255, 255, 255)

        val gv = VolumetricLight(lights = emptyList(), samples = 0, antiAlias = RAYS_PAST_AN_INT, background = white)
            .render(onePixelCamera(), emptyMesh(), 1, 1)

        assertEquals(white, Gartmap(gv).pixels[0])
    }

    @Test
    fun applyTakesTheMeanOfMoreRaysThanAnIntSumHolds() {
        // the white lamp has no falloff, so each ray adds all the light that a channel holds
        val zb = freshZBuffer(1, 1, fill = argb(255, 10, 20, 30))

        VolumetricLight(lights = listOf(LightSource(Vec3(0f, 0f, 0f))), samples = 1, falloff = Falloff.NONE, antiAlias = RAYS_PAST_AN_INT)
            .apply(zb, onePixelCamera(), emptyMesh())

        assertEquals(argb(255, 255, 255, 255), sampleColor(zb, 0, 0))
    }

    // a camera for a picture of one pixel. the ray of that pixel goes along the axis
    private fun onePixelCamera() = Camera(screenCx = 0.5f, screenCy = 0.5f, scale = 4f, distance = 4f)

    // a strong red lamp behind the wall of [wallToTheLeft], and 64 rays in each pixel
    private fun lampBehindAWallEdge(background: Int) = VolumetricLight(
        lights = listOf(LightSource(Vec3(-5f, 0f, 3f), color = argb(255, 255, 0, 0))),
        samples = 8,
        strength = 20f,
        falloff = Falloff.NONE,
        antiAlias = 64,
        background = background,
    )

    /**
     * An opaque black wall in the plane z = 0, from far left to x = 0.125. For the default
     * camera that edge is at 8.5 px, the middle of the pixel in column 8.
     */
    private fun wallToTheLeft(): Mesh {
        val black = argb(255, 0, 0, 0)
        val a = Vec3(-10f, -10f, 0f)
        val b = Vec3(0.125f, -10f, 0f)
        val c = Vec3(0.125f, 10f, 0f)
        val d = Vec3(-10f, 10f, 0f)
        return Mesh(listOf(Face(a, d, c, black), Face(a, c, b, black)))
    }

    private fun alpha(c: Int): Int = (c shr 24) and 0xFF

    private fun overBlack(gv: Gartvas): IntArray {
        val page = Gartvas(Dimension(16, 16))
        page.canvas.clear(argb(255, 0, 0, 0))
        page.canvas.drawImage(gv.snapshot(), 0f, 0f)
        return Gartmap(page).pixels
    }

    private fun defaultCamera() = Camera(screenCx = 8f, screenCy = 8f, scale = 4f, distance = 4f)

    /**
     * A single triangle at z = 1 covering the screen center for the default
     * 16x16 camera. Winding chosen so the normal points -z (back toward the
     * camera eye at z = -4).
     *   a = (-1,-1,1), b = (0,1,1), c = (1,-1,1)
     *   edge1 = (1,2,0), edge2 = (2,0,0), normal = edge1 x edge2 = (0,0,-4)
     */
    private fun frontTriangle(color: Int): Face = Face(
        a = Vec3(-1f, -1f, 1f),
        b = Vec3(0f, 1f, 1f),
        c = Vec3(1f, -1f, 1f),
        color = color,
    )

    /**
     * An axis-aligned quad (two triangles) at z = z, big enough to fully
     * cover the camera's view. Winding gives normals pointing -z.
     */
    private fun frontWall(z: Float, color: Int): Mesh {
        val a = Vec3(-10f, -10f, z)
        val b = Vec3(10f, -10f, z)
        val c = Vec3(10f, 10f, z)
        val d = Vec3(-10f, 10f, z)
        return Mesh(listOf(
            Face(a, d, c, color),
            Face(a, c, b, color),
        ))
    }

    private fun assertNear(expected: Int, actual: Int, tolerance: Int) {
        assertTrue(
            kotlin.math.abs(expected - actual) <= tolerance,
            "expected $expected ± $tolerance, got $actual",
        )
    }

    private fun red(c: Int): Int = (c shr 16) and 0xFF
    private fun green(c: Int): Int = (c shr 8) and 0xFF
    private fun blue(c: Int): Int = c and 0xFF

    private companion object {
        // the smallest count of rays whose alphas, 255 each, are more than an Int holds
        const val RAYS_PAST_AN_INT = Int.MAX_VALUE / 255 + 1
    }
}
