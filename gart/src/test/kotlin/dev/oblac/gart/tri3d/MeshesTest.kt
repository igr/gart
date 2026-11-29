package dev.oblac.gart.tri3d

import dev.oblac.gart.color.Palette
import dev.oblac.gart.vector.Vec3
import dev.oblac.gart.vector.vec3
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MeshesTest {

    // one color for each side, in the order of cube: front, back, left, right, top, bottom
    private val sides = Palette.of(10, 20, 30, 40, 50, 60)

    @Test
    fun cubeKeepsItsFacesAndTheirOrder() {
        val v = arrayOf(
            vec3(-1, -1, -1), vec3(1, -1, -1),
            vec3(1, 1, -1), vec3(-1, 1, -1),
            vec3(-1, -1, 1), vec3(1, -1, 1),
            vec3(1, 1, 1), vec3(-1, 1, 1),
        )
        val expected = listOf(
            Face(v[0], v[1], v[2], 10),
            Face(v[0], v[2], v[3], 10),
            Face(v[5], v[4], v[7], 20),
            Face(v[5], v[7], v[6], 20),
            Face(v[4], v[0], v[3], 30),
            Face(v[4], v[3], v[7], 30),
            Face(v[1], v[5], v[6], 40),
            Face(v[1], v[6], v[2], 40),
            Face(v[3], v[2], v[6], 50),
            Face(v[3], v[6], v[7], 50),
            Face(v[4], v[5], v[1], 60),
            Face(v[4], v[1], v[0], 60),
        )

        assertEquals(expected, cube(sides).faces)
    }

    @Test
    fun boxPutsEachColorOnItsSide() {
        val box = box(Vec3(1f, 2f, 3f), Vec3(4f, 6f, 8f), sides)

        assertEquals(12, box.faces.size)
        assertSide(box, color = 10) { it.z == 3f }
        assertSide(box, color = 20) { it.z == 8f }
        assertSide(box, color = 30) { it.x == 1f }
        assertSide(box, color = 40) { it.x == 4f }
        assertSide(box, color = 50) { it.y == 6f }
        assertSide(box, color = 60) { it.y == 2f }
    }

    @Test
    fun boxCornersStayInsideTheTwoGivenCorners() {
        val box = box(Vec3(1f, 2f, 3f), Vec3(4f, 6f, 8f), sides)

        val corners = box.faces.flatMap { listOf(it.a, it.b, it.c) }.toSet()
        val expected = setOf(
            Vec3(1f, 2f, 3f), Vec3(4f, 2f, 3f), Vec3(4f, 6f, 3f), Vec3(1f, 6f, 3f),
            Vec3(1f, 2f, 8f), Vec3(4f, 2f, 8f), Vec3(4f, 6f, 8f), Vec3(1f, 6f, 8f),
        )
        assertEquals(expected, corners)
    }

    @Test
    fun boxShowsOnlyTheSidesThatLookAtTheEye() {
        // the eye of this camera is at (0, 0, -10)
        val camera = Camera(screenCx = 50f, screenCy = 50f, scale = 10f, distance = 10f)

        // a box ahead: the eye sees its front, not its back
        val ahead = box(Vec3(-1f, -2f, -3f), Vec3(1f, 2f, 3f), sides)
        assertTrue(shows(camera, ahead, 10))
        assertFalse(shows(camera, ahead, 20))

        // a box far to the right: the eye sees its left side, not its right side
        val right = box(Vec3(50f, -1f, -1f), Vec3(52f, 1f, 1f), sides)
        assertTrue(shows(camera, right, 30))
        assertFalse(shows(camera, right, 40))

        // a box far down the y axis: the eye sees the side at the smaller y
        val down = box(Vec3(-1f, 50f, -1f), Vec3(1f, 52f, 1f), sides)
        assertTrue(shows(camera, down, 60))
        assertFalse(shows(camera, down, 50))
    }

    private fun assertSide(box: Mesh, color: Int, onSide: (Vec3) -> Boolean) {
        val faces = box.faces.filter { it.color == color }
        assertEquals(2, faces.size, "a side is two triangles, color $color")
        for (f in faces) {
            assertTrue(onSide(f.a) && onSide(f.b) && onSide(f.c), "color $color is on the wrong side: $f")
        }
    }

    private fun shows(camera: Camera, box: Mesh, color: Int): Boolean {
        val faces = box.faces.filter { it.color == color }
        assertEquals(2, faces.size)
        assertEquals(camera.isFrontFacing(faces[0]), camera.isFrontFacing(faces[1]), "the two triangles of a side look the same way")
        return camera.isFrontFacing(faces[0])
    }
}
