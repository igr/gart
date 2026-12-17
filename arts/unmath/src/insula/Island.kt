package insula

internal const val N = 3
internal val side = (1..N).fold(1) { s, _ -> s * 10 }
internal val cells = side * side

internal inline fun neighbours(at: Int, visit: (Int) -> Unit) {
    val x = at % side
    if (x > 0) visit(at - 1)
    if (x < side - 1) visit(at + 1)
    if (at >= side) visit(at - side)
    if (at < cells - side) visit(at + side)
}

internal data class Jump(val pair: Int, val at: Int, val painted: Int, val before: Int, val gain: Int)

internal class Island {
    // keep both dates. a square may wait a long time to join the first island.
    val painted = IntArray(cells)
    val joined = IntArray(cells)
    val distance = IntArray(cells)
    var distanceLimit = 0
        private set
    var start = -1
        private set
    var last = 0
        private set
    var best = Jump(0, 0, 0, 0, 0)
        private set

    fun draw(pi: ByteArray) {
        val queue = IntArray(cells)
        var cursor = 0
        fun group(): Int {
            var value = 0
            repeat(N) {
                val digit = pi[cursor++].toInt() - '0'.code
                require(digit in 0..9) { "expected digit $cursor" }
                value = 10 * value + digit
            }
            return value
        }

        var count = 0
        var area = 0
        while (cursor + 2 * N <= pi.size) {
            val x = group()
            val y = group()
            val at = y * side + x
            val pair = cursor / (2 * N)
            if (painted[at] != 0) continue
            painted[at] = pair
            count++
            if (count == 1) start = at
            var touches = at == start
            neighbours(at) { if (joined[it] != 0) touches = true }
            if (!touches) continue

            // flood only the part that just joined. each square enters the queue once.
            var head = 0
            var tail = 1
            queue[0] = at
            joined[at] = pair
            while (head < tail) {
                val from = queue[head++]
                neighbours(from) {
                    if (painted[it] != 0 && joined[it] == 0) {
                        joined[it] = pair
                        distance[it] = distance[from] + 1
                        queue[tail++] = it
                    }
                }
            }
            if (tail > best.gain) {
                best = Jump(pair, at, count, area, tail)
                distanceLimit = distance[queue[tail - 1]]
            }
            area += tail
            if (area == cells) {
                last = pair
                return
            }
        }
        error("pi ran out at $count painted squares")
    }
}
