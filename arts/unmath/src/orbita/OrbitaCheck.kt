package orbita

import dev.oblac.gart.math.Complex
import dev.oblac.gart.math.TAU

private const val EPS = 1e-9
private val digits = piDigits().map { it.digitToInt() }.toIntArray()
private val directions = Array(10) { Complex.fromPolar(1.0, it * TAU / 10) }

private fun firstCrossing(compass: String): Int? {
    // turn the walk so the first step runs from (0, 0) to (1, 0)
    val start = compass.indexOf(digits.first().digitToChar())
    val step = Array(10) { d -> directions[(compass.indexOf(d.digitToChar()) - start + 10) % 10] }
    var x = 1.0
    var y = 0.0
    for (i in 1..digits.lastIndex) {
        val (dx, dy) = step[digits[i]]
        val nextY = y + dy
        // both segments must cross in their interiors. ignore touches and retracing
        if (y < -EPS && nextY > EPS || y > EPS && nextY < -EPS) {
            val at = x - dx * y / dy
            if (at > EPS && at < 1.0 - EPS) return i + 1
        }
        x += dx
        y = nextY
    }
    return null
}

// java @"$(git rev-parse --show-toplevel)/arts/unmath/build/classpath.txt" orbita.OrbitaCheckKt
fun main() {
    val matches = sortedSetOf<String>()
    fun search(compass: String, rest: String) {
        if (rest.isEmpty()) {
            if (firstCrossing(compass) == digits.size) matches += compass
            return
        }
        for (i in rest.indices) search(compass + rest[i], rest.removeRange(i, i + 1))
    }
    search("0", "123456789") // rotations give the same walk

    check(COMPASS in matches) { "$COMPASS first crosses on step ${firstCrossing(COMPASS)}" }
    println("First crossing on step ${digits.size} for ${matches.size} compasses in ${matches.size / 2} mirror pairs")
    for (compass in matches) {
        val mirror = "0" + compass.drop(1).reversed()
        check(mirror in matches)
        if (compass < mirror) println("$compass  $mirror" + if (compass == COMPASS) "  Orbita" else "")
    }
}
