package dev.oblac.gart.tri3d

import dev.oblac.gart.vector.Vec3
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * A tree of boxes around the faces of a mesh. It finds the face that a ray hits first, and it
 * tests only the faces near the ray. [RayMesh] tests every face, so the tree is faster for a
 * mesh with many faces.
 *
 * [firstHit] and [isOccluded] give the answers of the [RayMesh] functions of the same name.
 * One tree is for one mesh, and many threads can use it at the same time.
 *
 * The tree is for the meshes of a picture. Its hit can be different from the hit of [RayMesh]
 * in these cases:
 * - A face that is thinner than about 1e-8 of its length
 * - A ray direction with a part that is very near 0, but not 0.
 */
class MeshTree(mesh: Mesh) {

    internal val root: Node? = mesh.faces
        .flatMapIndexed { index, face -> leaves(face, index) }
        .takeIf { it.isNotEmpty() }
        ?.let(::grow)

    /**
     * The hit of the ray `origin + t * dir` on the nearest face, with t more than [epsilon] and
     * less than [maxT]. If the ray hits no face there, the result is null. If two faces have the
     * same t, the hit is on the face that is first in the mesh.
     *
     * [epsilon] is a distance of 0 or more. A ray that is parallel to a face does not hit it, by
     * the rule of [RayMesh].
     */
    fun firstHit(origin: Vec3, dir: Vec3, maxT: Float = Float.MAX_VALUE, epsilon: Float = 1e-4f): Hit? {
        require(epsilon >= 0f) { "the tree takes an epsilon of 0 or more" }
        val tree = root ?: return null
        val search = Search(origin, dir, maxT, epsilon)
        if (search.cuts(tree)) search.visit(tree)
        return search.hit()
    }

    /**
     * True when the ray `origin + t * dir` hits a face with t more than [epsilon] and less than
     * [maxT]. It gives the answer of [RayMesh.isOccluded], and it stops at the first face that it
     * finds. [epsilon] is a distance of 0 or more.
     */
    fun isOccluded(origin: Vec3, dir: Vec3, maxT: Float, epsilon: Float = 1e-4f): Boolean {
        require(epsilon >= 0f) { "the tree takes an epsilon of 0 or more" }
        val tree = root ?: return false
        val search = Search(origin, dir, maxT, epsilon)
        return search.cuts(tree) && search.blocked(tree)
    }

    // a face, its place in the mesh, and the box from min to max that the tree sorts it by.
    // the place breaks a tie, the way the loop of RayMesh does
    internal class Leaf(val face: Face, val index: Int, val min: Vec3, val max: Vec3) {
        val middle = (min + max) / 2f
    }

    // a box from min to max that holds all the leaves below it. only a node with no children has leaves
    internal class Node(val min: Vec3, val max: Vec3, val leaves: Array<Leaf>, val left: Node?, val right: Node?)

    // one ray on its way down the tree. it keeps the best hit so far
    internal class Search(val origin: Vec3, val dir: Vec3, val maxT: Float, val epsilon: Float) {
        // 1 / d of each axis, two times: a little under it for the low side of a box, a little
        // over it for the high side. the float math of the box test rounds, and with these two
        // numbers the part of the ray in a box only gets longer. so rounding never puts a box
        // out of the way of the ray, and the boxes do not have to be fat.
        // these and the eye below are plain floats, not Vec3, on purpose: the box test reads
        // them for each box, and with four Vec3 here a render took 5% more time
        private val toLowX = inverse(dir.x, down = true)
        private val toLowY = inverse(dir.y, down = true)
        private val toLowZ = inverse(dir.z, down = true)
        private val toHighX = inverse(dir.x, down = false)
        private val toHighY = inverse(dir.y, down = false)
        private val toHighZ = inverse(dir.z, down = false)

        // the eye, for the low side of a box and for the high side. see eye()
        private val aboveX = eye(origin.x, dir.x, up = true)
        private val aboveY = eye(origin.y, dir.y, up = true)
        private val aboveZ = eye(origin.z, dir.z, up = true)
        private val belowX = eye(origin.x, dir.x, up = false)
        private val belowY = eye(origin.y, dir.y, up = false)
        private val belowZ = eye(origin.z, dir.z, up = false)

        private var t = Float.MAX_VALUE
        private var found: Leaf? = null

        // where the box test stops: at the best hit so far, or at maxT. it stays under MISS
        private var end = min(t, maxT)

        // the part of the ray inside the box in hand, as two values of t
        private var near = 0f
        private var far = 0f


        fun hit(): Hit? = found?.let { Hit(t, it.face) }

        // the ray cuts the box of this node. the child that it enters first goes first, because
        // a hit there often closes the other child
        fun visit(node: Node) {
            for (leaf in node.leaves) test(leaf)
            val left = node.left ?: return
            val right = node.right ?: return
            val toLeft = enter(left)
            val toRight = enter(right)
            if (toLeft <= toRight) both(left, toLeft, right, toRight) else both(right, toRight, left, toLeft)
        }

        // is any face of this node in the way? the ray cuts the box of the node. the order of
        // the children does not matter here, because the first hit ends the search
        fun blocked(node: Node): Boolean {
            for (leaf in node.leaves) {
                if (RayMesh.intersectT(origin, dir, leaf.face, maxT, epsilon) != null) return true
            }
            val left = node.left ?: return false
            val right = node.right ?: return false
            return (cuts(left) && blocked(left)) || (cuts(right) && blocked(right))
        }

        // does the ray cut the box of this node, before the best hit so far?
        fun cuts(node: Node) = enter(node) != MISS

        private fun both(first: Node, toFirst: Float, second: Node, toSecond: Float) {
            if (toFirst == MISS) return
            visit(first)
            if (toSecond <= end) visit(second)
        }

        private fun test(leaf: Leaf) {
            val at = RayMesh.intersectT(origin, dir, leaf.face, maxT, epsilon) ?: return
            val first = found
            if (at < t || (at == t && first != null && leaf.index < first.index)) {
                t = at
                found = leaf
                end = at // a hit is before maxT
            }
        }

        // the t where the ray enters the box of the node. MISS when it does not, or only
        // after the best hit so far
        private fun enter(node: Node): Float {
            near = 0f
            far = end
            val cut = clip(node.min.x, node.max.x, aboveX, belowX, toLowX, toHighX)
                && clip(node.min.y, node.max.y, aboveY, belowY, toLowY, toHighY)
                && clip(node.min.z, node.max.z, aboveZ, belowZ, toLowZ, toHighZ)
            return if (cut) near else MISS
        }

        // one axis of the box test: keeps the part of near..far that is between lo and hi.
        // a ray along another axis has an infinite inverse here, and a and b are infinite too:
        // the ray is between lo and hi all the time, or never
        private fun clip(lo: Float, hi: Float, above: Float, below: Float, toLo: Float, toHi: Float): Boolean {
            val a = (lo - above) * toLo
            val b = (hi - below) * toHi
            near = max(near, min(a, b))
            far = min(far, max(a, b))
            return near <= far
        }

        // 1 / d for one side of a box: under it for the low side (down), over it for the high side
        private fun inverse(d: Float, down: Boolean): Float {
            val inv = 1f / d
            return inv * (if (down == inv > 0f) 1f - STEP else 1f + STEP)
        }

        // the eye on one axis, for the low side of a box (up) or for the high side. it is the
        // origin, but a ray that does not move along the axis can be exactly on a side of a box.
        // that gives 0 * infinity in clip, which is not a number, and the box is lost. so there
        // the eye is one float step into the box
        private fun eye(o: Float, d: Float, up: Boolean) = when {
            d != 0f -> o
            up -> Math.nextUp(o)
            else -> Math.nextDown(o)
        }
    }

    private companion object {
        const val TWIG = 4      // a node with this many leaves or fewer is not split
        const val MOST = 64     // the most leaves that one face gets

        // how far the two inverses of a search are from 1 / d, as a part of it: 2^-21. a float
        // operation rounds by 2^-24 of its result at the most, and this is more than all the
        // operations of the box test together
        const val STEP = 1f / 2_097_152f
        const val MISS = Float.POSITIVE_INFINITY

        val NO_LEAVES = emptyArray<Leaf>()

        // the leaves of one face. a long thin face gets a row of short boxes, and each of them
        // keeps the whole face. one box round a long beam is in the way of almost every ray near
        // it. on a cage of beams the short boxes halved the time
        fun leaves(face: Face, index: Int): List<Leaf> {
            val min = lower(lower(face.a, face.b), face.c)
            val max = upper(upper(face.a, face.b), face.c)
            val size = max - min
            val long = maxOf(size.x, size.y, size.z)
            // the middle one of the three. a sum minus the other two is wrong for a very long box
            val mid = max(min(size.x, size.y), min(max(size.x, size.y), size.z))
            if (long <= 2f * mid) return listOf(Leaf(face, index, min, max))

            val n = min(MOST, ceil(long / (2f * mid)).toInt())
            val along = when (long) {
                size.x -> Vec3(1f, 0f, 0f)
                size.y -> Vec3(0f, 1f, 0f)
                else -> Vec3(0f, 0f, 1f)
            }
            val across = Vec3.ONE - along
            return List(n) { k ->
                val from = min + along * (long * k / n)
                // the length is rounded, so the start plus the length is not always the end
                val to = if (k == n - 1) max else min + along * (long * (k + 1) / n)
                Leaf(face, index, from, max * across + to * along)
            }
        }

        fun grow(leaves: List<Leaf>): Node {
            if (leaves.size <= TWIG) {
                return Node(leaves.map { it.min }.reduce(::lower), leaves.map { it.max }.reduce(::upper), leaves.toTypedArray(), null, null)
            }

            // cut the leaves in two, halfway along the axis where their middles spread the most
            val middles = leaves.map { it.middle }
            val lo = middles.reduce(::lower)
            val hi = middles.reduce(::upper)
            val spread = hi - lo
            val along: (Vec3) -> Float = when {
                spread.x >= spread.y && spread.x >= spread.z -> Vec3::x
                spread.y >= spread.z -> Vec3::y
                else -> Vec3::z
            }
            val cut = (along(lo) + along(hi)) / 2f
            var (near, far) = leaves.partition { along(it.middle) < cut }
            if (near.isEmpty() || far.isEmpty()) {
                // the middles are all in one spot and no cut parts them. half of the list goes to each side
                near = leaves.subList(0, leaves.size / 2)
                far = leaves.subList(leaves.size / 2, leaves.size)
            }

            val left = grow(near)
            val right = grow(far)
            return Node(lower(left.min, right.min), upper(left.max, right.max), NO_LEAVES, left, right)
        }

        fun lower(a: Vec3, b: Vec3) = Vec3(min(a.x, b.x), min(a.y, b.y), min(a.z, b.z))
        fun upper(a: Vec3, b: Vec3) = Vec3(max(a.x, b.x), max(a.y, b.y), max(a.z, b.z))
    }
}
