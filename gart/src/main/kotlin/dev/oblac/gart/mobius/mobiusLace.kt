package dev.oblac.gart.mobius

import dev.oblac.gart.gfx.Circle
import dev.oblac.gart.math.Complex
import kotlin.math.abs
import kotlin.math.acosh
import kotlin.math.cosh
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Lace made of circles: a disc filled with circles that touch and never overlap, in spirals and
 * rosettes that repeat at every size. All circles with a radius of at least [smallest] px, the
 * biggest first, inside [rim].
 *
 * It is the limit set of two Möbius maps that touch in as many places as they can. There is one
 * such pair for each fraction [p] / [q] from 0 to 1. 0/1 is the plain Apollonian gasket. 1/15 has
 * double spirals with many arms, and the smaller the fraction the longer they are. 3/10 is an even
 * packing. A fraction near to a simple one (5/13, 7/15) mixes the looks of its neighbours, and
 * `1 - p/q` is the mirror image.
 *
 * The circles never fill the disc completely, so the ground shows between them.
 */
fun mobiusLace(p: Int, q: Int, rim: Circle, smallest: Float = 1f): List<Circle> {
    require(smallest > 0f) { "smallest must be positive, got $smallest" }
    require(q in 1..MOST && p in 0..q && gcd(p, q) == 1) { "p/q must be a fraction from 0 to 1 in its lowest terms, q up to $MOST, got $p/$q" }
    return laceRings(p, q, smallest / rim.radius.toDouble(), SLACK)
        .map { Circle((rim.x + it.x * rim.radius).toFloat(), (rim.y - it.y * rim.radius).toFloat(), (it.r * rim.radius).toFloat()) }
        .sortedByDescending { it.radius }
}

private const val MOST = 60

// the way to a circle can lead over smaller ones, so it walks over these too. 0.25 still missed a few
private const val SLACK = 0.1

internal fun laceRings(p: Int, q: Int, smallest: Double, slack: Double): List<Ring> {
    val maps = mobiusPair(-Complex.i * cusp(p, q), Complex.real(2))
    // two words are pure shifts here, b and the one that belongs to p/q. each has its own family of
    // circles, and the first circle of a family goes through three points where the line touches itself
    val (word, partner) = words(p, q)
    val seeds = listOf(ring(maps, listOf(1), listOf(0)), ring(maps, word, partner))

    // one step of a or b at a time would lead over many tiny circles. the words on the way to p/q are
    // the big steps of this pair
    val steps = stepsTo(p, q).map { maps.word(it) }.flatMap { listOf(RingMap(it), RingMap(it.inverse())) }
    val least = smallest * slack
    // the walk comes back to each circle over many ways, every time a bit off by rounding. two circles
    // do not overlap, so their middles are at least two of the smallest radius apart, and half of one is
    // surely the same circle. dont make it much less: rounding wins and the walk never ends
    val near = least / 2
    val seen = HashMap<Long, MutableList<Ring>>()
    fun cell(x: Double, y: Double) = floor(x / least).toLong() * 73_856_093L + floor(y / least).toLong() * 19_349_663L
    fun isNew(c: Ring): Boolean {
        val x = c.x
        val y = c.y
        for (i in 0..3) {
            val there = seen[cell(if (i % 2 == 0) x - near else x + near, if (i < 2) y - near else y + near)] ?: continue
            if (there.any { it.bend > 0 == c.bend > 0 && hypot(it.x - x, it.y - y) < near }) return false
        }
        seen.getOrPut(cell(x, y)) { ArrayList(1) } += c
        return true
    }
    val found = mutableListOf<Ring>()
    val queue = ArrayDeque(seeds.filter { isNew(it) })
    while (queue.isNotEmpty()) {
        val c = queue.removeFirst()
        if (c.bend > 0 && c.r >= smallest) found += c
        for (m in steps) {
            val next = m(c)
            if (next.r >= least && isNew(next)) queue += next
        }
    }
    return found
}

/**
 * A circle as `bend |z|² + 2 (tiltX x + tiltY y) + rest = 0`. The bend is 1 / radius, and less than
 * 0 for the rim, which holds its outside. In these four numbers a map is only a few products.
 */
internal class Ring(val bend: Double, val tiltX: Double, val tiltY: Double, val rest: Double) {
    val r get() = 1 / abs(bend)
    val x get() = -tiltX / bend
    val y get() = -tiltY / bend

    // less than 0 on the side that belongs to the circle
    fun side(z: Complex) = bend * z.normSquared() + 2 * (tiltX * z.real + tiltY * z.imag) + rest

    fun flipped() = Ring(-bend, -tiltX, -tiltY, -rest)
}

// what a map does to the four numbers of a circle. it is linear, so it is enough to see where 1 goes
// in each of them
private class RingMap(map: Mobius) {
    private val m = DoubleArray(16)

    init {
        val back = map.inverse()
        for (k in 0..3) {
            val bend = if (k == 0) 1.0 else 0.0
            val tilt = Complex(if (k == 1) 1.0 else 0.0, if (k == 2) 1.0 else 0.0)
            val rest = if (k == 3) 1.0 else 0.0
            fun mix(u: Complex, v: Complex, s: Complex, t: Complex) =
                u.conjugate() * s * bend + u.conjugate() * tilt * t + v.conjugate() * tilt.conjugate() * s + v.conjugate() * t * rest
            val side = mix(back.a, back.c, back.b, back.d)
            m[k] = mix(back.a, back.c, back.a, back.c).real
            m[4 + k] = side.real
            m[8 + k] = side.imag
            m[12 + k] = mix(back.b, back.d, back.b, back.d).real
        }
    }

    private fun row(i: Int, c: Ring) = m[i] * c.bend + m[i + 1] * c.tiltX + m[i + 2] * c.tiltY + m[i + 3] * c.rest

    operator fun invoke(c: Ring) = Ring(row(0, c), row(4, c), row(8, c), row(12, c))
}

// the circle that stays in place under the shift [word]
private fun ring(maps: List<Mobius>, word: List<Int>, partner: List<Int>): Ring {
    val w = maps.word(word)
    val u = maps.word(partner)
    val p = w.sink()
    val q = u(p)
    val r = (w * u * w.inverse() * u.inverse()).sink()
    val v = q - p
    val t = r - p
    val k = 2 * (v.real * t.imag - v.imag * t.real)
    val m = Complex((t.imag * v.normSquared() - v.imag * t.normSquared()) / k, (v.real * t.normSquared() - t.real * v.normSquared()) / k)
    val radius = m.abs()
    val mid = p + m
    val ring = Ring(1 / radius, -mid.real / radius, -mid.imag / radius, (mid.normSquared() - radius * radius) / radius)
    // the side with no points of the lace in it is the disc
    val probe = maps.indices.map { (maps[it] * maps[(it + 1) % 4] * maps[it]).sink() }.maxBy { abs(ring.side(it)) }
    return if (ring.side(probe) > 0) ring else ring.flipped()
}

// the word that belongs to p/q and the one that makes a full pair with it. 0 is a, 3 undoes b
private fun words(p: Int, q: Int): Pair<List<Int>, List<Int>> {
    if (q == 1) return if (p == 0) listOf(0) to listOf(3) else listOf(3, 0) to listOf(0)
    var left = listOf(0)
    var right = listOf(3)
    farey(p, q) { goLeft ->
        val middle = right + left
        if (goLeft) right = middle else left = middle
    }
    return right + left to left
}

private fun stepsTo(p: Int, q: Int): List<List<Int>> {
    val res = mutableListOf(listOf(0), listOf(1))
    var left = listOf(0)
    var right = listOf(3)
    if (q > 1) farey(p, q) { goLeft ->
        val middle = right + left
        res += middle
        if (goLeft) right = middle else left = middle
    }
    res += right + left
    return res
}

// the way to p/q in the tree of fractions. every fraction lies between two simpler ones, and their
// sums top and bottom give it
private inline fun farey(p: Int, q: Int, step: (goLeft: Boolean) -> Unit) {
    var (lp, lq) = 0 to 1
    var (rp, rq) = 1 to 0
    while (true) {
        val mp = lp + rp
        val mq = lq + rq
        if (mp == p && mq == q) return
        val goLeft = p * mq < mp * q
        if (goLeft) {
            rp = mp
            rq = mq
        } else {
            lp = mp
            lq = mq
        }
        step(goLeft)
    }
}

private fun traceOf(p: Int, q: Int, mu: Complex): Complex {
    val ta = -Complex.i * mu
    if (p == 0) return ta
    var left = ta
    var right = Complex.real(2)
    var middle = ta + Complex.i * 2.0
    farey(p, q) { goLeft ->
        val next = left * middle - right
        val other = middle * right - left
        if (goLeft) {
            right = middle
            middle = next
        } else {
            left = middle
            middle = other
        }
    }
    return middle
}

// the number at which the word of p/q becomes a pure shift, trace 2. the equation has many answers and
// only one is on the rim, where things touch. so start far out, where the answer is known, and walk in
// along the line where the trace is real
private fun cusp(p: Int, q: Int): Complex {
    var mu = Complex(2.0 * p / q, 4.0)
    val far = acosh(traceOf(p, q, mu).abs() / 2)
    for (i in STEPS downTo 0) {
        val goal = 2 * cosh(far * i / STEPS)
        for (k in 0 until 60) {
            val h = 1e-6
            val slope = (traceOf(p, q, mu + h) - traceOf(p, q, mu - h)) / (2 * h)
            val move = (traceOf(p, q, mu) - goal) / slope
            mu -= move
            if (move.abs() < 1e-15) break
        }
    }
    return mu
}

private const val STEPS = 400

private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
