package dev.oblac.gart.mobius

import dev.oblac.gart.math.Complex
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import kotlin.math.min

/**
 * The one closed line that two Möbius maps pile their points up on, curled into spirals at every
 * size. It never crosses itself. It fits into the middle of [area], and no detail bigger than
 * [detail] px is left out. The last point joins the first one, which is not repeated.
 *
 * [ta] and [tb] are the traces of the two maps. They are the only knobs. Good ones are close to 2:
 * 1.87 + 0.1i with 1.87 - 0.1i is a chain of curls, 1.91 + 0.05i twice has long arms. From 2 up,
 * as 2.2 and 2.2, the line gets calm, and big numbers give nearly a circle.
 *
 * Returns null for a pair that never settles: its points go everywhere and there is no line. Plain
 * numbers under 2 do that. An imaginary part helps: with 0.05 there is a line from about 1.9 up, with
 * 0.2 from about 1.8 and with 0.4 from about 1.65. The pairs near that limit are the wildest ones. It finds out on a rough line first: [patience] is how many steps that one may
 * take before it gives up. How fine the [detail] is makes no difference for that.
 *
 * At a trace of exactly 2 the line touches itself and closes up into discs. Use [mobiusLace] for
 * that, because here the tips where the discs touch can get lost.
 */
fun mobiusLine(ta: Complex, tb: Complex, area: Rect, detail: Float = 1f, patience: Int = 1_000_000): List<Point>? {
    require(detail > 0f) { "detail must be positive, got $detail" }
    require(area.width > 0f && area.height > 0f) { "the area is empty" }
    val maps = mobiusPair(ta, tb)
    var step = 0.5
    var line = trace(maps, step, patience.toLong(), DEEPEST) ?: return null
    fun refine(to: Double): Boolean {
        // a line is less than a plane, so half the step is less than four times the work
        val finer = step / to
        line = trace(maps, to, (4 * line.tried * finer * finer).toLong() + 1000, Int.MAX_VALUE) ?: return false
        step = to
        return true
    }
    // lines come in very different sizes, some are 2 wide and some 20
    while (step * 50 > line.points.maxOf { it.abs() }) if (!refine(step / 2)) return null
    val size = scaleInto(line.points, area)
    if (!size.isFinite()) return null
    while (step > detail / size) if (!refine(maxOf(step / 4, detail / size))) return null
    val fine = line.points
    val k = scaleInto(fine, area)
    val midX = (fine.minOf { it.real } + fine.maxOf { it.real }) / 2
    val midY = (fine.minOf { it.imag } + fine.maxOf { it.imag }) / 2
    return fine.map {
        Point((area.left + area.width / 2 + (it.real - midX) * k).toFloat(), (area.top + area.height / 2 - (it.imag - midY) * k).toFloat())
    }
}

private fun scaleInto(line: List<Complex>, area: Rect): Double = min(
    area.width / (line.maxOf { it.real } - line.minOf { it.real }),
    area.height / (line.maxOf { it.imag } - line.minOf { it.imag })
)

// a word this long in the rough line is one that goes round for ever
private const val DEEPEST = 100_000

private class Traced(val points: List<Complex>, val tried: Long)

private class Word(val map: Mobius, val next: Int)

// all words of the two maps as a tree. each one holds a stretch of the line, and its three longer words
// split that stretch in order. so a walk that always goes the same way round finds the points in order
private fun trace(maps: List<Mobius>, detail: Double, patience: Long, deepest: Int): Traced? {
    fun end(vararg letters: Int) = maps.word(letters.map { (it + 8) % 4 }).sink()
    // the points that show how wide a stretch is: its start, its three parts, and where the letter leads alone
    val marks = List(4) { t ->
        val first = maps[t](end(t + 1, t, t - 1, t - 2))
        val second = maps[t](end(t, t - 1, t - 2, t - 3))
        val last = maps[t](end(t - 1, t - 2, t - 3, t - 4))
        listOf(end(t, t + 1, t + 2, t + 3), first, end(t), second, last)
    }
    val line = mutableListOf<Complex>()
    val stack = ArrayDeque<Word>()
    for (t in 0..3) stack += Word(Mobius.IDENTITY, t)
    var tried = 0L
    while (stack.isNotEmpty()) {
        if (++tried > patience || stack.size > deepest) return null
        val w = stack.removeLast()
        val points = marks[w.next].map { w.map(it) }
        val wide = points.maxOf { (it - points[0]).normSquared() }
        if (wide.isNaN()) return null
        if (wide < detail * detail) {
            // they are all closer than the detail, so most of them can go
            for (p in points) if (line.isEmpty() || (p - line.last()).normSquared() > detail * detail / 9) line += p
        } else {
            val longer = w.map * maps[w.next]
            for (n in intArrayOf(3, 0, 1)) stack += Word(longer, (w.next + n) % 4)
        }
    }
    if (line.size > 1 && (line.first() - line.last()).normSquared() < detail * detail / 9) line.removeLast()
    return Traced(line, tried)
}
