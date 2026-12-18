package sextans

import dev.oblac.gart.math.PrimeSieve

private val sieve = PrimeSieve(999_999)

internal class Prime(val n: Int, val steps: Int) {
    val previous = mutableListOf<Prime>()
    var routes = if (steps == 0) 1 else 0

    // each parent accounts for a whole block of routes
    fun route(index: Int): List<Prime> {
        require(index in 0 until routes)
        var skip = index
        for (p in previous) {
            if (skip < p.routes) return p.route(skip) + this
            skip -= p.routes
        }
        return listOf(this)
    }
}

internal val places = listOf(100_000, 10_000, 1_000, 100, 10, 1)

internal fun replaceDigit(n: Int, place: Int, digit: Int) = n + (digit - n / place % 10) * place

private inline fun neighbours(n: Int, visit: (Int) -> Unit) {
    for (place in places) {
        for (digit in 0..9) {
            val next = replaceDigit(n, place, digit)
            if (next != n && next >= 100_000 && sieve.isPrime(next)) visit(next)
        }
    }
}

internal fun smallestFactor(n: Int): Int {
    var d = 2
    while (d * d <= n) {
        if (n % d == 0) return d
        d++
    }
    return n
}

// finish a whole ring before the next one. that way i keep every shortest route,
// even if several of them reach the same prime on the same turn.
internal class Primes {
    val numbers = (100_000..sieve.limit).filter(sieve::isPrime)
    val byNumber = mutableMapOf<Int, Prime>()
    val rings = mutableListOf<List<Prime>>()
    val isolated: List<Int>

    init {
        val root = Prime(numbers.first(), 0)
        byNumber[root.n] = root
        rings += listOf(root)
        while (true) {
            val ring = mutableListOf<Prime>()
            for (p in rings.last()) neighbours(p.n) { n ->
                val q = byNumber.getOrPut(n) { Prime(n, rings.size).also { ring.add(it) } }
                if (q.steps == rings.size) {
                    q.previous += p
                    q.routes += p.routes
                }
            }
            if (ring.isEmpty()) break
            rings += ring
        }
        isolated = numbers.filterNot(byNumber::containsKey)
        for (p in isolated) neighbours(p) { error("$p connects to $it") }
    }
}
