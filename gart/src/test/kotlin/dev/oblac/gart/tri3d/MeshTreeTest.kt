package dev.oblac.gart.tri3d

import dev.oblac.gart.color.Palette
import dev.oblac.gart.vector.Vec3
import kotlin.math.sign
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MeshTreeTest {

    private val origin = Vec3(0f, 0f, 0f)
    private val ahead = Vec3(0f, 0f, 1f)

    // a triangle in the x/y plane at the given z. the ray along +z from the origin hits it
    private fun triangleAt(z: Float, color: Int) =
        Face(Vec3(-1f, -1f, z), Vec3(1f, -1f, z), Vec3(0f, 1f, z), color)

    @Test
    fun firstHitIsTheNearestFace() {
        val near = triangleAt(5f, color = 1)
        val far = triangleAt(8f, color = 2)
        val tree = MeshTree(Mesh(listOf(far, near)))

        val hit = tree.firstHit(origin, ahead)

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-4f)
        assertEquals(near, hit.face)
    }

    @Test
    fun aRayThatPassesBesideTheFaceHasNoHit() {
        val tree = MeshTree(Mesh(listOf(triangleAt(5f, color = 1))))
        assertNull(tree.firstHit(origin, Vec3(0.9f, 0.9f, 1f).normalize()))
    }

    @Test
    fun anEmptyMeshHasNoHit() {
        assertNull(MeshTree(Mesh(emptyList())).firstHit(origin, ahead))
    }

    @Test
    fun aHitPastMaxTDoesNotCount() {
        val tree = MeshTree(Mesh(listOf(triangleAt(5f, color = 1))))
        assertNull(tree.firstHit(origin, ahead, maxT = 4f))
        assertNotNull(tree.firstHit(origin, ahead, maxT = 6f))
    }

    @Test
    fun aFaceBehindTheOriginDoesNotCount() {
        val tree = MeshTree(Mesh(listOf(triangleAt(-5f, color = 1))))
        assertNull(tree.firstHit(origin, ahead))
    }

    @Test
    fun ofTwoFacesAtTheSameDistanceTheFirstInTheMeshWins() {
        // two triangles in one plane. they are in different places, but both cover the ray
        val left = Face(Vec3(-3f, -1f, 5f), Vec3(1f, -1f, 5f), Vec3(-1f, 2f, 5f), color = 1)
        val right = Face(Vec3(-1f, -1f, 5f), Vec3(3f, -1f, 5f), Vec3(1f, 2f, 5f), color = 2)
        // faces far to each side, off the ray. with them the tree keeps the two triangles in different boxes
        val others = listOf(-52f, -51f, -50f, 50f, 51f, 52f).map { x ->
            Face(Vec3(x, -1f, 5f), Vec3(x + 0.5f, -1f, 5f), Vec3(x, 1f, 5f), color = 3)
        }

        assertEquals(left, MeshTree(Mesh(listOf(left, right) + others)).firstHit(origin, ahead)?.face)
        assertEquals(right, MeshTree(Mesh(listOf(right, left) + others)).firstHit(origin, ahead)?.face)
    }

    @Test
    fun manyFacesOnOneSpotStillGiveTheFirstOne() {
        // no box can part these faces. the tree must stop, and it must keep the order of the mesh
        val faces = List(1000) { triangleAt(5f, color = it) }
        val tree = MeshTree(Mesh(faces))

        assertEquals(0, tree.firstHit(origin, ahead)?.face?.color)
    }

    @Test
    fun facesThatShareOneMiddleAreAllInTheTree() {
        // 40 triangles with the same middle (0, 0, 5), so no cut parts them. face k is the same
        // triangle in x/y, tilted to the plane z = 5 - (k / 3) * x. at y = 0 it runs from x = -2 to 2.
        // a ray along -x at the height z = 5 - (2k - 1) / 3 meets plane j at x = (2k - 1) / j.
        // that is past 2 for j < k (a miss), and it is largest for j = k. so face k is the first hit
        val faces = List(40) { k ->
            Face(Vec3(-3f, -3f, 5f + k), Vec3(3f, -3f, 5f - k), Vec3(0f, 6f, 5f), color = k)
        }
        val mesh = Mesh(faces)
        val tree = MeshTree(mesh)

        for (k in 1 until 40) {
            val hit = tree.firstHit(Vec3(10f, 0f, 5f - (2 * k - 1) / 3f), Vec3(-1f, 0f, 0f))
            assertEquals(k, hit?.face?.color, "the ray for face $k")
        }
    }

    @Test
    fun aLongThinFaceIsHitAlongItsWholeLength() {
        // a strip of two triangles, 64 long and 1 wide, in the plane z = 5
        val strip = Mesh(
            listOf(
                Face(Vec3(0f, 0f, 5f), Vec3(64f, 0f, 5f), Vec3(64f, 1f, 5f), color = 1),
                Face(Vec3(0f, 0f, 5f), Vec3(64f, 1f, 5f), Vec3(0f, 1f, 5f), color = 1),
            )
        )
        val tree = MeshTree(strip)

        for (k in 0 until 128) {
            val x = 0.25f + k * 0.5f
            val hit = tree.firstHit(Vec3(x, 0.5f, 0f), ahead)
            assertNotNull(hit, "the ray at x = $x")
            assertEquals(5f, hit.t, 1e-4f)
        }
        // and not past its ends or beside it
        assertNull(tree.firstHit(Vec3(-0.25f, 0.5f, 0f), ahead))
        assertNull(tree.firstHit(Vec3(64.25f, 0.5f, 0f), ahead))
        assertNull(tree.firstHit(Vec3(32f, 1.25f, 0f), ahead))
    }

    @Test
    fun aFaceWithAVeryLongBoxDoesNotBreakTheTree() {
        // the box of this face is 1e8 by 1 by 1. in floats 1e8 + 1 + 1 is 1e8 again
        val face = Face(Vec3(0f, 0f, 0f), Vec3(1e8f, 1f, 0f), Vec3(0f, 0f, 1f), color = 1)
        val tree = MeshTree(Mesh(listOf(face)))

        // this ray goes through the face near its short end, 5 from its start
        val hit = tree.firstHit(Vec3(1f, -5f, 0.3f), Vec3(0f, 1f, 0f))

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-3f)
    }

    @Test
    fun givesTheHitsOfRayMeshOnASphere() {
        val mesh = sphere(24, 32) { stack, slice -> stack * 100 + slice }
        val tree = MeshTree(mesh)
        val rnd = Random(7)

        var hits = 0
        repeat(20_000) {
            // about a third of the origins are inside the sphere
            val o = Vec3(rnd.between(-1.2f, 1.2f), rnd.between(-1.2f, 1.2f), rnd.between(-1.2f, 1.2f))
            val d = rnd.direction()
            val expected = RayMesh.firstHit(o, d, mesh)
            assertEquals(expected, tree.firstHit(o, d), "origin $o dir $d")
            if (expected != null) hits++
        }
        // the test is empty if the rays hit nothing, or everything
        assertTrue(hits in 5_000..19_000, "hits: $hits")
    }

    @Test
    fun givesTheHitsOfRayMeshInACageOfBeams() {
        val mesh = cage()
        val tree = MeshTree(mesh)
        val rnd = Random(11)

        repeat(20_000) {
            val o = Vec3(rnd.between(-1f, 1f), rnd.between(-1f, 1f), rnd.between(-1f, 1f))
            val d = rnd.direction()
            assertEquals(RayMesh.firstHit(o, d, mesh), tree.firstHit(o, d), "origin $o dir $d")
        }
    }

    @Test
    fun givesTheHitsOfRayMeshForRaysAlongTheAxes() {
        // these rays have two zero parts in the direction, and some of them start on the plane of a face
        val mesh = cage()
        val tree = MeshTree(mesh)
        val axes = listOf(
            Vec3(1f, 0f, 0f), Vec3(-1f, 0f, 0f),
            Vec3(0f, 1f, 0f), Vec3(0f, -1f, 0f),
            Vec3(0f, 0f, 1f), Vec3(0f, 0f, -1f),
        )
        val steps = listOf(-1.12f, -0.88f, -0.5f, -0.12f, 0f, 0.12f, 0.3f, 0.88f, 1f, 1.12f)

        var hits = 0
        for (x in steps) for (y in steps) for (z in steps) for (d in axes) {
            val o = Vec3(x, y, z)
            val expected = RayMesh.firstHit(o, d, mesh)
            assertEquals(expected, tree.firstHit(o, d), "origin $o dir $d")
            if (expected != null) hits++
        }
        assertTrue(hits > 1_000, "hits: $hits")
    }

    @Test
    fun givesTheHitsOfRayMeshWithItsOwnMaxTAndEpsilon() {
        val mesh = cage()
        val tree = MeshTree(mesh)
        val rnd = Random(3)

        repeat(10_000) {
            val o = Vec3(rnd.between(-1f, 1f), rnd.between(-1f, 1f), rnd.between(-1f, 1f))
            val d = rnd.direction()
            val expected = RayMesh.firstHit(o, d, mesh, maxT = 0.7f, epsilon = 1e-6f)
            assertEquals(expected, tree.firstHit(o, d, maxT = 0.7f, epsilon = 1e-6f), "origin $o dir $d")
        }
    }

    @Test
    fun anEpsilonUnderZeroIsRejected() {
        val tree = MeshTree(Mesh(listOf(triangleAt(5f, color = 1))))

        assertFailsWith<IllegalArgumentException> { tree.firstHit(origin, ahead, epsilon = -0.0001f) }
        assertFailsWith<IllegalArgumentException> { tree.isOccluded(origin, ahead, maxT = 10f, epsilon = -0.0001f) }
    }

    @Test
    fun aFaceFarAwayLeavesTheBoxesOfTheOtherFacesSmall() {
        // one face is 100000 away from a floor of 8192 small faces. each ray goes to one point
        // of the floor, so it must be in the boxes of a few floor faces only
        val away = Face(Vec3(100_000f, 0f, 0f), Vec3(100_001f, 0f, 0f), Vec3(100_000f, 1f, 0f), color = 1)
        val tree = MeshTree(Mesh(floor(64) + away))

        val straight = tree.inTheWay(Vec3(0.37f, 0.41f, -1f), ahead)
        val slanted = tree.inTheWay(Vec3(0.3f, 0.2f, -1f), Vec3(0.07f, 0.21f, 1f))

        assertTrue(straight in 1..16, "faces in the way of the straight ray: $straight")
        assertTrue(slanted in 1..16, "faces in the way of the slanted ray: $slanted")
    }

    @Test
    fun aMeshAndAnEyeFarFromTheOriginHaveSmallBoxes() {
        // the floor and the eye move together, 100000 along x and y. the ray still goes to
        // one point of the floor
        val away = Vec3(100_000f, 100_000f, 0f)
        val tree = MeshTree(Mesh(floor(64).placed(1f, away)))

        val straight = tree.inTheWay(away + Vec3(0.37f, 0.41f, -1f), ahead)
        val slanted = tree.inTheWay(away + Vec3(0.3f, 0.2f, -1f), Vec3(0.07f, 0.21f, 1f))

        assertTrue(straight in 1..16, "faces in the way of the straight ray: $straight")
        assertTrue(slanted in 1..16, "faces in the way of the slanted ray: $slanted")
    }

    @Test
    fun aVerySmallMeshAndAVeryLargeMeshHaveSmallBoxes() {
        for (size in listOf(1e-6f, 1e6f)) {
            val tree = MeshTree(Mesh(floor(64).placed(size, Vec3.ZERO)))

            val faces = tree.inTheWay(Vec3(0.37f * size, 0.41f * size, -1f), ahead)

            assertTrue(faces in 1..16, "faces in the way for a floor of size $size: $faces")
        }
    }

    @Test
    fun givesTheHitsOfRayMeshWhenTheEyeIsFarFromTheMesh() {
        // from 70000 away a float holds a coordinate of the cage to 0.008 only. the box test
        // must round out of the boxes there too, with the eye far away or the mesh
        val rnd = Random(12)
        for (meshAt in listOf(Vec3.ZERO, Vec3(70_000f, -30_000f, 0f))) {
            val mesh = Mesh(cage().faces.map { Face(it.a + meshAt, it.b + meshAt, it.c + meshAt, it.color) })
            val tree = MeshTree(mesh)
            var hits = 0
            repeat(10_000) {
                val target = meshAt + Vec3(rnd.between(-1f, 1f), rnd.between(-1f, 1f), rnd.between(-1f, 1f))
                val o = if (meshAt == Vec3.ZERO) rnd.direction() * 70_000f else Vec3(rnd.between(-1f, 1f), rnd.between(-1f, 1f), rnd.between(-1f, 1f))
                val d = (target - o).normalize()
                val expected = RayMesh.firstHit(o, d, mesh)
                assertEquals(expected, tree.firstHit(o, d), "mesh at $meshAt, origin $o dir $d")
                if (expected != null) hits++
            }
            assertTrue(hits > 5_000, "hits for a mesh at $meshAt: $hits")
        }
    }

    @Test
    fun givesTheHitsOfRayMeshForACageOfAnySizeInAnyPlace() {
        val places = listOf(
            1f to Vec3(100_000f, 100_000f, 0f),
            1e-6f to Vec3.ZERO,
            1e6f to Vec3.ZERO,
            1e-3f to Vec3(-300f, 200f, 100f),
        )
        val rnd = Random(14)
        for ((size, at) in places) {
            val mesh = Mesh(cage().faces.placed(size, at))
            val tree = MeshTree(mesh)
            var hits = 0
            repeat(10_000) {
                val o = at + Vec3(rnd.between(-1f, 1f), rnd.between(-1f, 1f), rnd.between(-1f, 1f)) * size
                val d = rnd.direction()
                // an epsilon of 0: the default one is larger than the small cage
                val expected = RayMesh.firstHit(o, d, mesh, epsilon = 0f)
                assertEquals(expected, tree.firstHit(o, d, epsilon = 0f), "size $size at $at, origin $o dir $d")
                val shadow = RayMesh.isOccluded(o, d, mesh, maxT = 0.5f * size, epsilon = 0f)
                assertEquals(shadow, tree.isOccluded(o, d, maxT = 0.5f * size, epsilon = 0f), "shadow, size $size at $at, origin $o dir $d")
                if (expected != null) hits++
            }
            assertTrue(hits > 5_000, "hits for size $size at $at: $hits")
        }
    }

    @Test
    fun givesTheHitsOfRayMeshForRaysAtTheCornersOfTheFaces() {
        // a corner of a face is on the sides of its box, so these rays go along the sides of
        // the boxes or through their corners. the first ones are exact, the others are rounded
        val axes = listOf(Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f), Vec3(0f, 0f, 1f))
        val rnd = Random(15)
        for (mesh in listOf(cage(), Mesh(floor(8)), Mesh(floor(8).placed(3f, Vec3(-40f, 25f, 7f))))) {
            val tree = MeshTree(mesh)
            val corners = mesh.faces.flatMap { listOf(it.a, it.b, it.c) }.distinct()
            var hits = 0
            for (corner in corners) {
                val rays = ArrayList<Pair<Vec3, Vec3>>()
                for (axis in axes) for (way in listOf(1f, -1f)) rays += (corner - axis * (2f * way)) to (axis * way)
                repeat(6) {
                    val o = corner + Vec3(rnd.between(-3f, 3f), rnd.between(-3f, 3f), rnd.between(-3f, 3f))
                    rays += o to (corner - o)
                    rays += o to (corner - o).normalize()
                }
                for ((o, d) in rays) for (epsilon in listOf(1e-4f, 0f)) {
                    val expected = RayMesh.firstHit(o, d, mesh, epsilon = epsilon)
                    assertEquals(expected, tree.firstHit(o, d, epsilon = epsilon), "origin $o dir $d epsilon $epsilon")
                    val shadow = RayMesh.isOccluded(o, d, mesh, maxT = 1f, epsilon = epsilon)
                    assertEquals(shadow, tree.isOccluded(o, d, maxT = 1f, epsilon = epsilon), "shadow, origin $o dir $d epsilon $epsilon")
                    if (expected != null) hits++
                }
            }
            assertTrue(hits > corners.size * 6, "hits: $hits of ${corners.size} corners")
        }
    }

    @Test
    fun aLongThinFaceIsHitAtItsTwoEnds() {
        // the short boxes of a long face must reach its two ends exactly. the length of the
        // face is rounded, so the start plus the length is not always the end
        val rnd = Random(16)
        repeat(300) {
            val from = -rnd.between(100f, 5_000f)
            val to = rnd.between(1e-4f, 1e-2f)
            val strip = Mesh(
                listOf(
                    Face(Vec3(from, 0f, 5f), Vec3(to, 0f, 5f), Vec3(to, 1f, 5f), color = 1),
                    Face(Vec3(from, 0f, 5f), Vec3(to, 1f, 5f), Vec3(from, 1f, 5f), color = 1),
                )
            )
            val tree = MeshTree(strip)

            for (x in listOf(from, Math.nextUp(from), Math.nextDown(to), to)) {
                val eye = Vec3(x, 0.5f, 0f)
                assertNotNull(RayMesh.firstHit(eye, ahead, strip), "RayMesh, strip from $from to $to, ray at x = $x")
                assertNotNull(tree.firstHit(eye, ahead), "strip from $from to $to, ray at x = $x")
            }
        }
    }

    @Test
    fun theSearchDoesNotGoIntoABoxThatTheRayMisses() {
        // a tree made by hand. the face is on the ray, but its box is not. so a search that
        // goes into that box finds the face
        val leaf = MeshTree.Leaf(triangleAt(5f, color = 1), 0, Vec3(10f, 10f, 5f), Vec3(11f, 11f, 5f))
        val missed = MeshTree.Node(leaf.min, leaf.max, arrayOf(leaf), null, null)
        val empty = MeshTree.Node(Vec3(-1f, -1f, 4f), Vec3(1f, 1f, 6f), emptyArray(), null, null)

        for (children in listOf(empty to missed, missed to empty)) {
            val root = MeshTree.Node(Vec3(-1f, -1f, 4f), Vec3(11f, 11f, 6f), emptyArray(), children.first, children.second)
            val search = MeshTree.Search(origin, ahead, maxT = Float.MAX_VALUE, epsilon = 1e-4f)

            search.visit(root)

            assertNull(search.hit())
        }
    }

    @Test
    fun theSearchDoesNotGoIntoABoxThatStartsPastTheBestHit() {
        // a tree made by hand. the first box has a face 5 away. the second box starts 8 away,
        // but its face is only 3 away. so a search that goes into the second box gives that face
        val near = MeshTree.Leaf(triangleAt(5f, color = 1), 0, Vec3(-1f, -1f, 5f), Vec3(1f, 1f, 5f))
        val hidden = MeshTree.Leaf(triangleAt(3f, color = 2), 1, Vec3(-1f, -1f, 8f), Vec3(1f, 1f, 9f))
        val first = MeshTree.Node(near.min, near.max, arrayOf(near), null, null)
        val second = MeshTree.Node(hidden.min, hidden.max, arrayOf(hidden), null, null)

        for (children in listOf(first to second, second to first)) {
            val root = MeshTree.Node(Vec3(-1f, -1f, 5f), Vec3(1f, 1f, 9f), emptyArray(), children.first, children.second)
            val search = MeshTree.Search(origin, ahead, maxT = Float.MAX_VALUE, epsilon = 1e-4f)

            search.visit(root)

            assertEquals(1, search.hit()?.face?.color)
        }
    }

    @Test
    fun aRayOneFloatStepBesideABoxDoesNotCutIt() {
        // the eye is inside the box on y and z. on x it is one float step past the box, and it
        // goes away from it
        val box = MeshTree.Node(Vec3(0f, 0f, 0f), Vec3(1f, 1f, 1f), emptyArray(), null, null)
        val away = Vec3(0.25f, 0.1f, 0.1f)

        val beside = MeshTree.Search(Vec3(Math.nextUp(1f), 0.5f, 0.5f), away, maxT = Float.MAX_VALUE, epsilon = 1e-4f)
        val onTheSide = MeshTree.Search(Vec3(1f, 0.5f, 0.5f), away, maxT = Float.MAX_VALUE, epsilon = 1e-4f)

        assertFalse(beside.cuts(box), "one float step beside the box")
        assertTrue(onTheSide.cuts(box), "on the side of the box")
    }

    // how many faces are in the boxes that the ray cuts. a search tests these faces at the most
    private fun MeshTree.inTheWay(origin: Vec3, dir: Vec3): Int {
        val search = MeshTree.Search(origin, dir, maxT = Float.MAX_VALUE, epsilon = 1e-4f)
        fun count(node: MeshTree.Node?): Int =
            if (node == null || !search.cuts(node)) 0 else node.leaves.size + count(node.left) + count(node.right)
        return count(root)
    }

    // the faces at another size, in another place
    private fun List<Face>.placed(size: Float, at: Vec3) = map { Face(it.a * size + at, it.b * size + at, it.c * size + at, it.color) }

    // the square from 0 to 1 in the plane z = 0, as n x n cells of two faces each
    private fun floor(n: Int): List<Face> {
        val faces = ArrayList<Face>()
        for (i in 0 until n) for (j in 0 until n) {
            val low = Vec3(i / n.toFloat(), j / n.toFloat(), 0f)
            val high = Vec3((i + 1) / n.toFloat(), (j + 1) / n.toFloat(), 0f)
            faces += Face(low, Vec3(high.x, low.y, 0f), high, color = 1)
            faces += Face(low, high, Vec3(low.x, high.y, 0f), color = 1)
        }
        return faces
    }

    // ---- isOccluded

    @Test
    fun aFaceInTheWayOccludesTheRay() {
        val tree = MeshTree(Mesh(listOf(triangleAt(5f, color = 1))))
        assertTrue(tree.isOccluded(origin, ahead, maxT = 10f))
    }

    @Test
    fun aRayThatPassesBesideTheFaceIsNotOccluded() {
        val tree = MeshTree(Mesh(listOf(triangleAt(5f, color = 1))))
        assertFalse(tree.isOccluded(origin, Vec3(0.9f, 0.9f, 1f).normalize(), maxT = 10f))
    }

    @Test
    fun aFacePastMaxTDoesNotOcclude() {
        val tree = MeshTree(Mesh(listOf(triangleAt(5f, color = 1))))
        assertFalse(tree.isOccluded(origin, ahead, maxT = 4f))
    }

    @Test
    fun aRayThatStartsOnAFaceAndLeavesItIsNotOccluded() {
        val tree = MeshTree(Mesh(listOf(triangleAt(5f, color = 1))))
        assertFalse(tree.isOccluded(Vec3(0f, 0f, 5f), ahead, maxT = 10f))
    }

    @Test
    fun anEmptyMeshOccludesNothing() {
        assertFalse(MeshTree(Mesh(emptyList())).isOccluded(origin, ahead, maxT = 100f))
    }

    @Test
    fun isOccludedGivesTheAnswerOfRayMesh() {
        val rnd = Random(5)
        for (mesh in listOf(sphere(24, 32) { stack, slice -> stack * 100 + slice }, cage())) {
            val tree = MeshTree(mesh)
            var occluded = 0
            repeat(20_000) {
                val o = Vec3(rnd.between(-1.2f, 1.2f), rnd.between(-1.2f, 1.2f), rnd.between(-1.2f, 1.2f))
                val d = rnd.direction()
                val maxT = rnd.between(0.1f, 4f)
                // the second epsilon is the one that the shadow rays of VolumetricLight use
                for (epsilon in listOf(1e-4f, 1e-6f)) {
                    val expected = RayMesh.isOccluded(o, d, mesh, maxT, epsilon)
                    assertEquals(expected, tree.isOccluded(o, d, maxT, epsilon), "origin $o dir $d maxT $maxT epsilon $epsilon")
                    if (expected) occluded++
                }
            }
            // the test is empty if every ray is free, or none
            assertTrue(occluded in 4_000..36_000, "occluded: $occluded")
        }
    }

    @Test
    fun isOccludedGivesTheAnswerOfRayMeshForShadowRaysThatStartNearAFace() {
        // the rays of a light pass: from a point 0.01 off a face, on each side of it, to a lamp
        val mesh = sphere(24, 32) { stack, slice -> stack * 100 + slice }
        val tree = MeshTree(mesh)
        val rnd = Random(9)
        val lamps = listOf(Vec3(0.3f, 0.2f, -0.1f), Vec3(3f, -2f, 1.5f))

        var occluded = 0
        repeat(10_000) {
            val face = mesh.faces[rnd.nextInt(mesh.faces.size)]
            val u = rnd.nextFloat()
            val v = rnd.nextFloat() * (1f - u)
            val onFace = face.a + (face.b - face.a) * u + (face.c - face.a) * v
            val off = face.normal().normalize() * (if (rnd.nextBoolean()) 0.01f else -0.01f)
            val p = onFace + off
            for (lamp in lamps) {
                val toLamp = lamp - p
                val distance = toLamp.length()
                val d = toLamp / distance
                val expected = RayMesh.isOccluded(p, d, mesh, distance, epsilon = 1e-6f)
                assertEquals(expected, tree.isOccluded(p, d, distance, epsilon = 1e-6f), "from $p to $lamp")
                if (expected) occluded++
            }
        }
        assertTrue(occluded in 2_000..18_000, "occluded: $occluded")
    }

    @Test
    fun isOccludedAgreesWithFirstHit() {
        val mesh = cage()
        val tree = MeshTree(mesh)
        val rnd = Random(13)

        repeat(5_000) {
            val o = Vec3(rnd.between(-1f, 1f), rnd.between(-1f, 1f), rnd.between(-1f, 1f))
            val d = rnd.direction()
            assertEquals(tree.firstHit(o, d) != null, tree.isOccluded(o, d, maxT = Float.MAX_VALUE), "origin $o dir $d")
        }
    }

    @Test
    fun epsilonIsOnlyTheNearestDistanceOfAHit() {
        // the hit is 5 away. an epsilon of 1 keeps it, an epsilon of 6 does not
        val tree = MeshTree(Mesh(listOf(triangleAt(5f, color = 1))))

        val hit = tree.firstHit(origin, ahead, epsilon = 1f)

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-4f)
        assertTrue(tree.isOccluded(origin, ahead, maxT = 10f, epsilon = 1f))
        assertNull(tree.firstHit(origin, ahead, epsilon = 6f))
        assertFalse(tree.isOccluded(origin, ahead, maxT = 10f, epsilon = 6f))
    }

    @Test
    fun aFaceWithNoAreaGivesNoHitAndNoShadow() {
        // the three corners are on one line. each ray goes through a point of that line
        val tree = MeshTree(Mesh(listOf(Face(Vec3(0f, 0f, 0f), Vec3(1f, 2f, 3f), Vec3(2f, 4f, 6f), color = 1))))
        val rnd = Random(7)
        var hits = 0
        var shadows = 0
        repeat(20_000) {
            val on = Vec3(1f, 2f, 3f) * (2f * rnd.nextFloat())
            val dir = Vec3(rnd.between(-0.5f, 0.5f), rnd.between(-0.5f, 0.5f), rnd.between(-0.5f, 0.5f))
            if (tree.firstHit(on - dir, dir) != null) hits++
            if (tree.isOccluded(on - dir, dir, maxT = 10f, epsilon = 1e-6f)) shadows++
        }

        assertEquals(0, hits, "hits")
        assertEquals(0, shadows, "shadows")
    }

    @Test
    fun aVeryLargeFaceIsHit() {
        val large = Face(Vec3(-1e10f, -1e10f, 5f), Vec3(1e10f, -1e10f, 5f), Vec3(0f, 1e10f, 5f), color = 1)
        val tree = MeshTree(Mesh(listOf(large)))

        val hit = tree.firstHit(origin, ahead)

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-3f)
        assertTrue(tree.isOccluded(origin, ahead, maxT = 10f))
    }

    @Test
    fun aRayThroughTheDiagonalOfAWallHitsTheWall() {
        // a 15 x 7 wall of two faces. each face starts at the corner that is not on the
        // diagonal, and the ray goes exactly through a point of that diagonal
        val low = Vec3(0f, 0f, 5f)
        val high = Vec3(15f, 7f, 5f)
        val wall = Mesh(listOf(Face(Vec3(15f, 0f, 5f), high, low, color = 1), Face(Vec3(0f, 7f, 5f), low, high, color = 2)))
        val tree = MeshTree(wall)
        val eye = Vec3(5.625f, 2.625f, 0f)

        val hit = tree.firstHit(eye, ahead)

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-4f)
        assertTrue(tree.isOccluded(eye, ahead, maxT = 10f))
    }

    @Test
    fun ofAGrazingFaceAndAFaceInFrontOfItTheOneInFrontIsTheHit() {
        // the ray meets the far face near a corner, 1 away, at an angle just over the limit for
        // a level ray. the near face is square to the ray, 0.9999 away. the distance to the far
        // face must be more exact than that gap, for RayMesh and for the tree
        val rnd = Random(21)
        var wrongInRayMesh = 0
        var wrongInTree = 0
        repeat(2_000) {
            val d = rnd.direction()
            val corner = Vec3(rnd.between(-1f, 1f), rnd.between(-1f, 1f), rnd.between(-1f, 1f))
            // the far face goes from its corner the way of the ray on each axis, so that the
            // corner is the first point of its box that the ray comes to
            val across = Vec3(sign(d.x) * rnd.between(0.2f, 1f), sign(d.y) * rnd.between(0.2f, 1f), sign(d.z) * rnd.between(0.2f, 1f))
            val level = d.cross(across).normalize() // the normal of a face that the ray lies in
            val along = d + level * rnd.between(1.5e-4f, 4e-4f) // and the face tilts a little out of the ray
            val far = Face(corner, corner + along, corner + across, color = 1)
            val o = corner + (along + across) * 2e-5f - d

            val middle = o + d * 0.9999f
            val side = d.cross(level)
            val near = Face(middle + level * 0.01f, middle - level * 0.005f + side * 0.01f, middle - level * 0.005f - side * 0.01f, color = 2)

            val mesh = Mesh(listOf(far, near))
            if (RayMesh.firstHit(o, d, mesh)?.face != near) wrongInRayMesh++
            if (MeshTree(mesh).firstHit(o, d)?.face != near) wrongInTree++
        }

        assertEquals(0, wrongInRayMesh, "RayMesh")
        assertEquals(0, wrongInTree, "tree")
    }

    // three beams through each point of a 3 x 3 x 3 lattice, as boxes. 27 beams, 324 faces
    private fun cage(): Mesh {
        val h = 0.12f
        val wall = 1.12f
        val sides = Palette.of(1, 2, 3, 4, 5, 6)
        val beams = ArrayList<Mesh>()
        for (i in -1..1) for (j in -1..1) {
            beams += box(Vec3(-wall, i - h, j - h), Vec3(wall, i + h, j + h), sides)
            beams += box(Vec3(i - h, -wall, j - h), Vec3(i + h, wall, j + h), sides)
            beams += box(Vec3(i - h, j - h, -wall), Vec3(i + h, j + h, wall), sides)
        }
        return Mesh(beams.flatMap { it.faces })
    }

    private fun Random.between(a: Float, b: Float) = a + nextFloat() * (b - a)

    private fun Random.direction(): Vec3 {
        while (true) {
            val v = Vec3(between(-1f, 1f), between(-1f, 1f), between(-1f, 1f))
            val length = v.length()
            if (length > 0.1f && length <= 1f) return v / length
        }
    }
}
