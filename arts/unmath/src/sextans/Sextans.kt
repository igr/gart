package sextans

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Key
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import java.io.File

/*
 * sextans. change one digit. keep only primes. how far can you go?
 *
 * i start at 100003, the smallest six-digit prime. on each move i replace
 * exactly one digit. the result has to be another six-digit prime.
 * 100003 → 200003 works. 100003 → 900003 fails because 900003 = 3 × 300001.
 *
 * ## Findings
 *
 * ### Six isolated primes
 *
 * i can reach 68,900 of the 68,906 six-digit primes, counting the start.
 * every move works in reverse, so i can get from any of those primes to any other.
 *
 * the six orange circles outside the drawing are the only isolated primes.
 *
 *     294001   505447   584141   604171   929573   971767
 *
 * each has 53 possible changes. the first digit has 8 alternatives because
 * it can't be zero, and the other five have 9 each. all 53 give composite numbers.
 *
 * ### Six moves between the extremes
 *
 * i tried to reach 999983, the largest six-digit prime, from 100003. five digits
 * differ, but every first move that gets one of them right gives a composite number.
 * there's exactly one shortest route. the first digit has to change twice.
 *
 *     100003 → 200003 → 200903 → 200983 → 209983 → 299983 → 999983
 *
 * six digits, six isolated primes, six moves between the two extremes.
 *
 * ### Alternating remainders
 *
 * when i divide the six isolated primes by 4 in increasing order, the remainders
 * alternate perfectly.
 *
 *     prime    294001   505447   584141   604171   929573   971767
 *     mod 4         1        3        1        3        1        3
 *
 * by Fermat's theorem on sums of two squares, an odd prime is a sum of two
 * integer squares exactly when the remainder is 1. so every other prime here
 * is the area of a square whose corners lie on grid intersections.
 *
 *     294001 = 540² + 49²     584141 = 754² + 125²     929573 = 938² + 223²
 *
 * ### The mirror of 137
 *
 * pair up the six isolated primes this way and each sum leaves the same
 * remainder when divided by 137.
 *
 *     294001 + 929573 = 137 ×  8931 + 27
 *     505447 + 584141 = 137 ×  7953 + 27
 *     604171 + 971767 = 137 × 11503 + 27
 *
 * ## Reading the drawing
 *
 * ### Rings
 *
 * ring 0 is the centre, 100003. ring 1 holds every prime i can reach in one
 * move. ring 2 holds the primes i reach for the first time in two moves.
 * i keep going outwards, so each prime's ring is the length of its shortest
 * route from the centre. the six isolated primes sit outside all the rings.
 *
 *     100003 → 200003 → 200903
 *     ring 0   ring 1   ring 2
 *
 * ### Sectors
 *
 * to place a prime around its ring, i add its digits until one digit remains.
 * only 1, 2, 4, 5, 7 and 8 can occur. the other results mean a multiple of 3.
 * each of the six results gets its own sector.
 *
 * 200003 gives 2 + 3 = 5. 200903 gives 2 + 9 + 3 = 14, then 1 + 4 = 5.
 * both sit in sector 5, one ring apart. i turn each successive ring about
 * 22° anticlockwise to make the spiral. within each sector i spread the
 * primes slightly in numerical order.
 *
 * ### Threads
 *
 * coloured threads join primes one move apart on neighbouring rings. the colours
 * run from teal to gold as the rings grow. the white line traces a shortest route
 * to the selected prime. the orange digit in each row shows what changed.
 *
 * ## Controls
 *
 * type a six-digit prime or use ← and → to change the destination.
 * ↑ and ↓ cycle through its shortest routes. R returns to 999983.
 * try 100003 for the ring counts, 294001 to see why every change fails,
 * or 986659 for 163 shortest routes.
 * for a still, use -Dheadless=1 -Dto=986659 -Droute=2.
 */

internal class Selection(val graph: Primes, target: Int, route: Int) {
    private var index = graph.numbers.binarySearch(target)
    val number get() = graph.numbers[index]
    val prime get() = graph.byNumber[number]
    var choice = route
        private set
    val path get() = prime?.route(choice - 1).orEmpty()
    private var typed = ""
    val hint get() = when (typed.length) {
        0 -> "Type a prime     ← →  Prime     ↑ ↓  Route     R  Reset"
        6 -> "$typed is not a six-digit prime. Type another number or press Backspace."
        else -> typed.padEnd(6, '_')
    }

    init {
        require(index >= 0) { "$target must be a six-digit prime" }
        require(route in 1..(prime?.routes ?: 1)) { "no route $route to $target" }
    }

    fun key(key: Key) {
        val digit = key.name.substringAfterLast('_').toIntOrNull()
        if (digit != null) {
            typed = (if (typed.length == 6) "" else typed) + digit
            if (typed.length < 6) return
            val found = graph.numbers.binarySearch(typed.toInt())
            if (found < 0) return
            index = found
            choice = 1
            typed = ""
            return
        }
        if (key == Key.KEY_BACKSPACE) {
            typed = typed.dropLast(1)
            return
        }
        val count = prime?.routes ?: 1
        when (key) {
            Key.KEY_UP -> choice = (choice - 2).mod(count) + 1
            Key.KEY_DOWN -> choice = choice % count + 1
            else -> {
                index = when (key) {
                    Key.KEY_LEFT -> (index - 1).mod(graph.numbers.size)
                    Key.KEY_RIGHT -> (index + 1) % graph.numbers.size
                    Key.KEY_R -> graph.numbers.lastIndex
                    else -> return
                }
                choice = 1
            }
        }
        typed = ""
    }
}

fun main(args: Array<String>) {
    val graph = Primes()
    val first = graph.numbers.first()
    val last = graph.numbers.last()
    val target = Selection(graph, pi("to", last), pi("route", 1))
    println("${graph.byNumber.size} reachable from $first. isolated ${graph.isolated}")
    println("shortest routes to ${target.number} = ${target.prime?.routes ?: 0}")
    println(target.path.joinToString(" → ") { it.n.toString() })

    val root = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
        .first { it.resolve("gradlew").isFile }
    val out = File(ps("out", root.resolve("output").resolve("sextans").path))
    out.mkdirs()
    val gart = Gart.of("sextans", side * 3 / 2, side)
    val g = gart.gartvas()
    val stars = graph.byNumber.values.associateWith { Star(it) }
    val art = gart.gartvas(gart.dimension(side, side))
    Gartmap(art).use {
        rosette(it, graph, stars)
        it.drawToCanvas()
    }
    val background = art.snapshot()
    fun draw() {
        art.canvas.drawImage(background, 0f, 0f)
        highlight(art.canvas, target.path, stars)
        outside(art.canvas, target, labels = false)
        plate(g.canvas, art, target)
    }
    draw()
    gart.saveImage(art, out.resolve("sextans.png").path)
    gart.saveImage(g, out.resolve("plate.png").path)
    if (!detectHeadlessFlags(args)) {
        val keys = font(FontFamily.RethinkSans, 26f)
        val ink = fillOf(BwColors.stoneGray)
        val view = gart.dimension(1800, 1260)
        gart.window(view, fps = 24, printFps = false).show { c, _, _ ->
            c.clear(BwColors.abyss)
            c.save()
            c.scale(1200f / side, 1200f / side)
            g.snapshot().use { c.drawImage(it, 0f, 0f) }
            c.restore()
            val hint = target.hint
            c.drawString(hint, (view.w - keys.measureTextWidth(hint)) / 2, 1230f, keys, ink)
        }.onKey {
            target.key(it)
            draw()
        }
    }
}
