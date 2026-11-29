package dev.oblac.gart.tri3d

import dev.oblac.gart.vector.Vec3
import java.math.BigDecimal
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RayMeshTest {

    // A unit triangle at z = 5, in the x/y plane:
    //   a = (-1, -1, 5), b = (1, -1, 5), c = (0, 1, 5)
    private val triangle = Mesh(
        listOf(
            Face(
                Vec3(-1f, -1f, 5f),
                Vec3(1f, -1f, 5f),
                Vec3(0f, 1f, 5f),
                color = 0xFFFFFFFF.toInt(),
            )
        )
    )

    @Test
    fun rayThroughCenterIsOccluded() {
        // Ray from origin straight down +z hits the triangle centroid at z=5
        val origin = Vec3(0f, 0f, 0f)
        val dir = Vec3(0f, 0f, 1f) // normalized
        val occluded = RayMesh.isOccluded(origin, dir, triangle, maxT = 10f)
        assertTrue(occluded)
    }

    @Test
    fun rayMissingTriangleIsNotOccluded() {
        // Ray pointing well outside the triangle bounds at z=5
        val origin = Vec3(0f, 0f, 0f)
        val dir = Vec3(0.9f, 0.9f, 1f).normalize() // hits (4.5, 4.5, 5) — outside triangle
        val occluded = RayMesh.isOccluded(origin, dir, triangle, maxT = 10f)
        assertFalse(occluded)
    }

    @Test
    fun rayHitBeyondMaxTIsNotOccluded() {
        // Ray would hit at t=5, but maxT=4 cuts it off
        val origin = Vec3(0f, 0f, 0f)
        val dir = Vec3(0f, 0f, 1f)
        val occluded = RayMesh.isOccluded(origin, dir, triangle, maxT = 4f)
        assertFalse(occluded)
    }

    @Test
    fun rayStartingOnTriangleGoingAwayIsNotOccluded() {
        // Origin on the triangle, ray points away from any other geometry.
        // Epsilon should reject self-hits at t ~= 0.
        val origin = Vec3(0f, 0f, 5f)
        val dir = Vec3(0f, 0f, 1f) // moving further in +z
        val occluded = RayMesh.isOccluded(origin, dir, triangle, maxT = 10f)
        assertFalse(occluded)
    }

    @Test
    fun rayParallelToTriangleIsNotOccluded() {
        // Ray in the plane of the triangle (z=5), moving in +x: never crosses the triangle plane
        val origin = Vec3(-5f, 0f, 5f)
        val dir = Vec3(1f, 0f, 0f)
        val occluded = RayMesh.isOccluded(origin, dir, triangle, maxT = 10f)
        assertFalse(occluded)
    }

    @Test
    fun emptyMeshIsNeverOccluded() {
        val empty = Mesh(emptyList())
        val occluded = RayMesh.isOccluded(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), empty, maxT = 100f)
        assertFalse(occluded)
    }

    @Test
    fun firstHitReturnsNullForMiss() {
        val origin = Vec3(0f, 0f, 0f)
        val dir = Vec3(0.9f, 0.9f, 1f).normalize()
        val hit = RayMesh.firstHit(origin, dir, triangle, maxT = 10f)
        assertEquals(null, hit)
    }

    @Test
    fun firstHitReturnsNullForEmptyMesh() {
        val empty = Mesh(emptyList())
        val hit = RayMesh.firstHit(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), empty, maxT = 100f)
        assertEquals(null, hit)
    }

    @Test
    fun firstHitReturnsTOfNearestFace() {
        // Two parallel unit triangles in the x/y plane, at z=5 and z=8.
        // A ray straight along +z must hit z=5 first.
        val near = Face(
            Vec3(-1f, -1f, 5f), Vec3(1f, -1f, 5f), Vec3(0f, 1f, 5f),
            color = 0xFF0000FF.toInt(),
        )
        val far = Face(
            Vec3(-1f, -1f, 8f), Vec3(1f, -1f, 8f), Vec3(0f, 1f, 8f),
            color = 0xFFFF0000.toInt(),
        )
        val mesh = Mesh(listOf(far, near)) // declare far first; nearest must still win

        val hit = RayMesh.firstHit(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), mesh, maxT = 20f)

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-4f)
        assertEquals(near, hit.face)
    }

    @Test
    fun firstHitRespectsMaxT() {
        // Hit at t=5, but maxT=4 cuts it off.
        val hit = RayMesh.firstHit(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), triangle, maxT = 4f)
        assertEquals(null, hit)
    }

    @Test
    fun ofTwoFacesInOnePlaneTheFirstInTheMeshIsTheHit() {
        // the two faces are in the plane z = 0.3, and both cover the middle of it. in exact
        // math their distances are one number. the double math gives two numbers that differ
        // in the last bits, for about a quarter of the rays, and only the float of a hit
        // makes them equal again
        val one = Face(Vec3(-8.52f, -4.28f, 0.3f), Vec3(9.24f, -3.72f, 0.3f), Vec3(0.68f, 8.84f, 0.3f), color = 1)
        val other = Face(Vec3(-5.2f, -8.8f, 0.3f), Vec3(9.6f, 4.4f, 0.3f), Vec3(-10.4f, 2.8f, 0.3f), color = 2)
        val rnd = Random(23)

        var rays = 0
        repeat(20_000) {
            val eye = near(rnd) * 30f
            val dir = Vec3(3.2f * rnd.nextFloat() - 1.6f, 3.2f * rnd.nextFloat() - 1.6f, 0.3f) - eye
            if (RayMesh.firstHit(eye, dir, Mesh(listOf(one))) == null || RayMesh.firstHit(eye, dir, Mesh(listOf(other))) == null) return@repeat
            rays++
            assertEquals(one, RayMesh.firstHit(eye, dir, Mesh(listOf(one, other)))?.face, "eye $eye dir $dir")
            assertEquals(other, RayMesh.firstHit(eye, dir, Mesh(listOf(other, one)))?.face, "eye $eye dir $dir")
        }
        assertTrue(rays > 19_000, "rays that hit the two faces: $rays")
    }

    @Test
    fun ofTwoFacesWithTheSameFloatDistanceTheFirstInTheMeshIsTheHit() {
        // the faces are 0.002 apart, and the eye is 100000 away. one float step is 0.008 there
        val front = Face(Vec3(-1f, -1f, -0.001f), Vec3(1f, -1f, -0.001f), Vec3(0f, 1f, -0.001f), color = 1)
        val back = Face(Vec3(-1f, -1f, 0.001f), Vec3(1f, -1f, 0.001f), Vec3(0f, 1f, 0.001f), color = 2)
        val eye = Vec3(0f, 0f, -100_000f)
        val ahead = Vec3(0f, 0f, 1f)

        assertEquals(RayMesh.firstHit(eye, ahead, Mesh(listOf(front)))?.t, RayMesh.firstHit(eye, ahead, Mesh(listOf(back)))?.t)
        assertEquals(front, RayMesh.firstHit(eye, ahead, Mesh(listOf(front, back)))?.face)
        assertEquals(back, RayMesh.firstHit(eye, ahead, Mesh(listOf(back, front)))?.face)
    }

    @Test
    fun firstHitConsistentWithIsOccluded() {
        // For a handful of rays, firstHit != null iff isOccluded(maxT = Float.MAX_VALUE).
        val origins = listOf(Vec3(0f, 0f, 0f), Vec3(0.5f, 0.2f, 0f), Vec3(-2f, -2f, 0f))
        val dirs = listOf(
            Vec3(0f, 0f, 1f),
            Vec3(0.2f, 0.1f, 1f).normalize(),
            Vec3(0.9f, 0.9f, 1f).normalize(),
        )
        for (o in origins) for (d in dirs) {
            val occ = RayMesh.isOccluded(o, d, triangle, maxT = Float.MAX_VALUE)
            val hit = RayMesh.firstHit(o, d, triangle, maxT = Float.MAX_VALUE)
            assertEquals(occ, hit != null, "mismatch at origin=$o dir=$d")
        }
    }

    @Test
    fun aSmallFaceIsHit() {
        // twice the area of this face is 4e-6. the size of a face is no reason to drop it
        val small = Mesh(
            listOf(Face(Vec3(-0.001f, -0.001f, 5f), Vec3(0.001f, -0.001f, 5f), Vec3(0f, 0.001f, 5f), color = 1))
        )

        val hit = RayMesh.firstHit(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), small)

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-4f)
        assertTrue(RayMesh.isOccluded(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), small, maxT = 10f))
    }

    @Test
    fun aFaceWithNoAreaIsNeverHit() {
        // the three corners are on one line, and the ray goes through that line
        val flat = Mesh(listOf(Face(Vec3(0f, 0f, 5f), Vec3(1f, 0f, 5f), Vec3(2f, 0f, 5f), color = 1)))

        assertEquals(null, RayMesh.firstHit(Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f), flat))
    }

    @Test
    fun theRuleForALevelRayIsAnAngleForAnyFaceSize() {
        // the limit is a cosine of 1e-4. a ray with the cosine 2e-4 to the normal of the face is
        // a hit, a ray with 5e-5 is level with the face. the size of the face does not change that
        for (size in listOf(0.01f, 1f, 100f)) {
            val hit = grazing(size, cosine = 2e-4f)
            assertNotNull(hit, "size $size, cosine 2e-4")
            assertEquals(2f * size, hit.t, 2f * size * 1e-3f)
            assertEquals(null, grazing(size, cosine = 5e-5f), "size $size, cosine 5e-5")
        }
    }

    @Test
    fun theLengthOfDirDoesNotChangeTheRuleForALevelRay() {
        // the same two rays at a face of size 1, with a dir that is 1000 long and 0.001 long.
        // t is in lengths of dir, so the hit 2 away is at t = 2 / length
        for (length in listOf(1000f, 0.001f)) {
            val hit = grazing(1f, cosine = 2e-4f, dirLength = length)
            assertNotNull(hit, "dir length $length, cosine 2e-4")
            assertEquals(2f / length, hit.t, 2f / length * 1e-3f)
            assertEquals(null, grazing(1f, cosine = 5e-5f, dirLength = length), "dir length $length, cosine 5e-5")
        }
    }

    @Test
    fun epsilonIsOnlyTheNearestDistanceOfAHit() {
        // the ray meets the triangle square on, 5 away. an epsilon of 1 keeps that hit: it is a
        // distance, not a limit for the angle
        val origin = Vec3(0f, 0f, 0f)
        val dir = Vec3(0f, 0f, 1f)

        val hit = RayMesh.firstHit(origin, dir, triangle, epsilon = 1f)

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-4f)
        assertTrue(RayMesh.isOccluded(origin, dir, triangle, maxT = 10f, epsilon = 1f))
        // a hit nearer than epsilon does not count
        assertEquals(null, RayMesh.firstHit(origin, dir, triangle, epsilon = 6f))
        assertFalse(RayMesh.isOccluded(origin, dir, triangle, maxT = 10f, epsilon = 6f))
    }

    @Test
    fun epsilonDoesNotMoveTheRuleForALevelRay() {
        // the hit is 2 away, so each of these epsilons lets it through as a distance
        for (epsilon in listOf(1e-6f, 1e-2f, 1f)) {
            assertNotNull(grazing(1f, cosine = 2e-4f, epsilon = epsilon), "epsilon $epsilon, cosine 2e-4")
            assertEquals(null, grazing(1f, cosine = 5e-5f, epsilon = epsilon), "epsilon $epsilon, cosine 5e-5")
        }
    }

    @Test
    fun aFaceWithNoAreaIsNotHitWhenRoundingGivesItADeterminant() {
        // the three corners are on one line and the normal of the face is exactly 0. each ray
        // goes through a point of that line. rounding gives some of them a determinant that is not 0
        val line = Mesh(listOf(Face(Vec3(0f, 0f, 0f), Vec3(1f, 2f, 3f), Vec3(2f, 4f, 6f), color = 1)))
        val rnd = Random(7)
        var hits = 0
        var shadows = 0
        repeat(20_000) {
            val on = Vec3(1f, 2f, 3f) * (2f * rnd.nextFloat())
            val dir = Vec3(rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f)
            if (RayMesh.firstHit(on - dir, dir, line) != null) hits++
            if (RayMesh.isOccluded(on - dir, dir, line, maxT = 10f)) shadows++
        }

        assertEquals(0, hits, "hits")
        assertEquals(0, shadows, "shadows")
    }

    @Test
    fun aVeryLargeFaceIsHit() {
        // the square of twice the area of this face is 1.6e41, more than a float holds
        val large = Mesh(
            listOf(Face(Vec3(-1e10f, -1e10f, 5f), Vec3(1e10f, -1e10f, 5f), Vec3(0f, 1e10f, 5f), color = 1))
        )

        val hit = RayMesh.firstHit(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), large)

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-3f)
        assertTrue(RayMesh.isOccluded(Vec3(0f, 0f, 0f), Vec3(0f, 0f, 1f), large, maxT = 10f))
    }

    @Test
    fun aThinFaceFarFromTheOriginIsHit() {
        // this face is 7071 long and its area is 0.5. the two products for its normal are near
        // 25 million and differ by 1. a float cannot hold that, so the math must be in doubles
        val thin = Mesh(listOf(Face(Vec3(0f, 0f, 5f), Vec3(5000f, 5001f, 5f), Vec3(4999f, 5000f, 5f), color = 1)))
        val ahead = Vec3(0f, 0f, 1f)

        // the ray goes through the middle of the line from the first corner to the middle of
        // the other side
        val hit = RayMesh.firstHit(Vec3(2499.75f, 2500.25f, 0f), ahead, thin)

        assertNotNull(hit)
        assertEquals(5f, hit.t, 1e-4f)
        // the face is 1.4e-4 wide there. a ray 0.25 to the side passes it
        assertEquals(null, RayMesh.firstHit(Vec3(2499.75f, 2500.5f, 0f), ahead, thin))
    }

    @Test
    fun aRayThroughTheDiagonalOfAWallHitsTheWall() {
        // a 15 x 7 wall of two faces. the ray goes exactly through a point of the diagonal
        // that they share. a face can start at any of its corners, in the two directions
        val low = Vec3(0f, 0f, 5f)
        val right = Vec3(15f, 0f, 5f)
        val high = Vec3(15f, 7f, 5f)
        val left = Vec3(0f, 7f, 5f)
        val holes = mutableListOf<String>()
        for ((i, first) in orders(low, right, high).withIndex()) {
            for ((j, second) in orders(low, high, left).withIndex()) {
                val wall = Mesh(listOf(first, second))
                val hit = RayMesh.firstHit(Vec3(5.625f, 2.625f, 0f), Vec3(0f, 0f, 1f), wall)
                if (hit == null) holes += "$i/$j" else assertEquals(5f, hit.t, 1e-4f)
            }
        }

        assertEquals(emptyList(), holes, "the corner orders that let the ray through")
    }

    @Test
    fun aRayOnTheLineOfAnEdgePastTheEndOfTheEdgeMissesTheFace() {
        // each ray goes exactly through the line of one edge, at a point that is not on the face
        val a = Vec3(-1f, -1f, 5f)
        val b = Vec3(1f, -1f, 5f)
        val c = Vec3(0f, 1f, 5f)
        val eyes = listOf(
            Vec3(3f, -1f, 0f), Vec3(-3f, -1f, 0f), // the line of a and b
            Vec3(-0.5f, 2f, 0f), Vec3(1.5f, -2f, 0f), // the line of b and c
            Vec3(0.5f, 2f, 0f), Vec3(-1.5f, -2f, 0f), // the line of c and a
        )
        for ((i, face) in orders(a, b, c).withIndex()) {
            for ((j, eye) in eyes.withIndex()) {
                val hit = RayMesh.firstHit(eye, Vec3(0f, 0f, 1f), Mesh(listOf(face)))
                assertEquals(null, hit, "corner order $i, ray $j")
            }
        }
    }

    @Test
    fun noRayPassesThroughTheDiagonalOfAQuad() {
        // a quad of two equal faces, as a side of a box has. corners and eyes have whole
        // coordinates, and the ray goes to a sixteenth of the diagonal. so each ray goes exactly
        // through the edge that the two faces share, and the floats hold all of it
        val rnd = Random(11)
        var cases = 0
        var holes = 0
        while (cases < 20_000) {
            val p = whole(rnd)
            val q = whole(rnd)
            val r1 = whole(rnd)
            val r2 = p + q - r1
            val eye = whole(rnd)
            val on = p + (q - p) * (rnd.nextInt(1, 16) / 16f)
            val dir = on - eye
            // the ray must not be near level with the quad, and the quad must have an area
            if (cosine(dir, p, q, r1) < 0.05f) continue
            cases++

            val first = orders(p, q, r1)[rnd.nextInt(6)]
            val second = orders(p, q, r2)[rnd.nextInt(6)]
            if (RayMesh.firstHit(eye, dir, Mesh(listOf(first, second))) == null) holes++
        }

        assertEquals(0, holes, "rays that went through the diagonal of a quad")
    }

    @Test
    fun noRayPassesThroughASharedEdgeWhenTheMathRounds() {
        // the ray sees one face on each side of the edge, so it goes into the surface there.
        // these numbers do not fit the doubles of the test, so the side of the edge is rounded
        val rnd = Random(21)
        var cases = 0
        var holes = 0
        while (cases < 20_000) {
            val pair = facesAtAnEdge(rnd) ?: continue
            if (pair.fold) continue
            cases++

            if (pair.hits() == 0) holes++
        }

        assertEquals(0, holes, "rays that went through a shared edge")
    }

    @Test
    fun aRayThatTouchesTheOutlineOfAFoldHitsItsTwoFacesOrNone() {
        // the ray sees the two faces on the same side of their edge, so the edge is the outline
        // of the fold and the ray only touches it. rounding puts the ray on the fold or beside
        // it. the two faces must get the same answer
        val p = Vec3(1f, 0.1f, 0.001f)
        val dir = Vec3(0.3f, 0.4f, 0.8660254f)
        for ((i, first) in orders(p, p * -4f, Vec3(0f, 1f, 0f)).withIndex()) {
            for ((j, second) in orders(p, p * -4f, Vec3(0f, 1f, 1f)).withIndex()) {
                val known = FacesAtAnEdge(first, second, dir * -1f, dir, fold = true)
                assertTrue(known.hits() != 1, "the known fold, corner orders $i/$j: a hit on one face only")
            }
        }

        val rnd = Random(22)
        var cases = 0
        var split = 0
        while (cases < 20_000) {
            val pair = facesAtAnEdge(rnd) ?: continue
            if (!pair.fold) continue
            cases++

            if (pair.hits() == 1) split++
        }

        assertEquals(0, split, "folds with a hit on one face only")
    }

    @Test
    fun aFaceCutInThreeHasNoHoleAtThePointOfTheCut() {
        // three faces share a point inside the face that they come from. the eye is the origin
        // and the direction is that point, so each ray goes exactly through it
        val rnd = Random(5)
        var cases = 0
        var holes = 0
        while (cases < 20_000) {
            val a = ahead(rnd)
            val b = ahead(rnd)
            val c = ahead(rnd)
            val cut = (a + b + c) / 3f
            if (cosine(cut, a, b, c) < 0.05f) continue
            cases++

            val parts = Mesh(
                listOf(
                    orders(a, b, cut)[rnd.nextInt(6)],
                    orders(b, c, cut)[rnd.nextInt(6)],
                    orders(c, a, cut)[rnd.nextInt(6)],
                )
            )
            if (RayMesh.firstHit(Vec3.ZERO, cut, parts) == null) holes++
        }

        assertEquals(0, holes, "rays that went through the shared corner of three faces")
    }

    @Test
    fun aRayFromTheMiddleOfABallThroughACornerPointHitsTheBall() {
        // six faces of the ball share each corner point, and they are not in one plane. the
        // direction of the ray is the point itself, so the ray goes exactly through it
        val ball = sphere(12, 16) { _, _ -> 1 }
        val corners = ball.faces.flatMap { listOf(it.a, it.b, it.c) }.distinct()

        val holes = corners.count { RayMesh.firstHit(Vec3.ZERO, it, ball) == null }

        assertEquals(0, holes, "holes at the ${corners.size} corner points")
    }

    @Test
    fun aRayFromFarAwayGetsTheAnswerOfExactMath() {
        // a face of size 1 near the origin, and an eye up to 100 million away. each ray goes to
        // a point in the plane of the face, on the face or near it
        val rnd = Random(9)
        var hits = 0
        var misses = 0
        for (far in listOf(1e3f, 1e5f, 1e7f, 1e8f)) {
            var wrong = 0
            repeat(5_000) {
                val a = near(rnd)
                val b = near(rnd)
                val c = near(rnd)
                val to = a + (b - a) * (2f * rnd.nextFloat() - 0.5f) + (c - a) * (2f * rnd.nextFloat() - 0.5f)
                val eye = to - near(rnd).normalize() * far
                val dir = to - eye
                if (cosine(dir, a, b, c) < 0.1f) return@repeat
                // exact math tells on which side of each edge the ray passes. a ray that is a
                // hair from an edge has no sure answer
                val sides = listOf(exactSide(eye, dir, b, c), exactSide(eye, dir, c, a), exactSide(eye, dir, a, b))
                val edges = listOf(c - b, a - c, b - a)
                val hair = 1e-12 * far
                if (sides.indices.any { abs(sides[it].toDouble()) < hair * dir.length() * edges[it].length() }) return@repeat
                val expected = sides.all { it.signum() > 0 } || sides.all { it.signum() < 0 }
                if (expected) hits++ else misses++

                val hit = RayMesh.firstHit(eye, dir, Mesh(listOf(Face(a, b, c, color = 1))))
                if ((hit != null) != expected) wrong++
            }
            assertEquals(0, wrong, "wrong answers for an eye $far away")
        }
        assertTrue(hits > 500 && misses > 500, "$hits hits and $misses misses")
    }

    // two faces that share an edge, and a ray that goes exactly through a point of that edge.
    // in a fold the ray sees the two faces on the same side of the edge
    private class FacesAtAnEdge(val first: Face, val second: Face, val eye: Vec3, val dir: Vec3, val fold: Boolean) {
        fun hits() = listOf(first, second).count { RayMesh.firstHit(eye, dir, Mesh(listOf(it))) != null }
    }

    // the edge goes from p to -4 times p, and the ray comes from -dir along dir. so the origin
    // is a point of the edge and of the ray, with no rounding. each face starts at any of its
    // corners, in the two directions. null when a face is near level with the ray
    private fun facesAtAnEdge(rnd: Random): FacesAtAnEdge? {
        val p = near(rnd)
        val q = p * -4f
        val r1 = near(rnd)
        val r2 = near(rnd)
        val dir = near(rnd)
        if (cosine(dir, p, q, r1) < 0.05f || cosine(dir, p, q, r2) < 0.05f) return null
        // on which side of the plane of the edge and the ray is each third corner?
        val side1 = exactSide(Vec3.ZERO, dir, p, r1).signum()
        val side2 = exactSide(Vec3.ZERO, dir, p, r2).signum()
        val first = orders(p, q, r1)[rnd.nextInt(6)]
        val second = orders(p, q, r2)[rnd.nextInt(6)]
        return FacesAtAnEdge(first, second, dir * -1f, dir, fold = side1 == side2)
    }

    // the side of a ray at the edge from p to q, in exact math: over 0 on one side, under 0 on the other
    private fun exactSide(eye: Vec3, dir: Vec3, p: Vec3, q: Vec3): BigDecimal {
        val px = big(p.x) - big(eye.x)
        val py = big(p.y) - big(eye.y)
        val pz = big(p.z) - big(eye.z)
        val qx = big(q.x) - big(eye.x)
        val qy = big(q.y) - big(eye.y)
        val qz = big(q.z) - big(eye.z)
        return big(dir.x) * (py * qz - pz * qy) + big(dir.y) * (pz * qx - px * qz) + big(dir.z) * (px * qy - py * qx)
    }

    private fun big(v: Float) = BigDecimal(v.toDouble())

    // a point in the cube from -1 to 1
    private fun near(rnd: Random) = Vec3(2f * rnd.nextFloat() - 1f, 2f * rnd.nextFloat() - 1f, 2f * rnd.nextFloat() - 1f)

    // a point in front of an eye at the origin that looks along +z
    private fun ahead(rnd: Random) = near(rnd) + Vec3(0f, 0f, 3f)

    private fun whole(rnd: Random) =
        Vec3(rnd.nextInt(-16, 17).toFloat(), rnd.nextInt(-16, 17).toFloat(), rnd.nextInt(-16, 17).toFloat())

    // the cosine between a ray and the normal of a face. 0 for a face with no area
    private fun cosine(dir: Vec3, a: Vec3, b: Vec3, c: Vec3): Float {
        val normal = (b - a).cross(c - a)
        val lengths = normal.length() * dir.length()
        return if (lengths == 0f) 0f else abs(normal.dot(dir)) / lengths
    }

    // one face in each order of its corners: from each corner, in the two directions
    private fun orders(a: Vec3, b: Vec3, c: Vec3) = listOf(
        Face(a, b, c, color = 1), Face(b, c, a, color = 1), Face(c, a, b, color = 1),
        Face(a, c, b, color = 1), Face(c, b, a, color = 1), Face(b, a, c, color = 1),
    )

    // a triangle in the x/y plane round the origin, and a ray to a point inside it. the ray
    // comes from 2 * size away, with the given cosine to the normal of the face
    private fun grazing(size: Float, cosine: Float, dirLength: Float = 1f, epsilon: Float = 1e-4f): Hit? {
        val face = Face(Vec3(-size, -size, 0f), Vec3(size, -size, 0f), Vec3(0f, size, 0f), color = 1)
        val unit = Vec3(sqrt(1f - cosine * cosine), 0f, cosine)
        val target = Vec3(0f, -size / 3f, 0f)
        return RayMesh.firstHit(target - unit * (2f * size), unit * dirLength, Mesh(listOf(face)), epsilon = epsilon)
    }
}
