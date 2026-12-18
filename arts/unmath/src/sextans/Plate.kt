package sextans

import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.drawCircle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.math.TAUf
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Font
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Point
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val title = font(FontFamily.Literata, 88f)
private val text = font(FontFamily.RethinkSans, 32f)
private val small = font(FontFamily.RethinkSans, 29f)
private val index = font(FontFamily.IBMPlexMono, 27f)
private val digit = font(FontFamily.IBMPlexMono, 55f)
private val changed = font(FontFamily.IBMPlexMonoBold, 55f)
private val white = fillOf(BwColors.paperWhite)
private val dim = fillOf(BwColors.stoneGray)
private val orange = fillOf(0xffff9451)
private val ring = strokeOf(orange.color, 3.5f)
private val line = strokeOf(BwColors.warmBlack4, 1.5f)

private fun Canvas.centered(s: String, p: Point, font: Font, paint: Paint) =
    drawString(s, p.x - font.measureTextWidth(s) / 2, p.y, font, paint)

internal fun outside(c: Canvas, target: Selection, labels: Boolean) {
    c.save()
    c.scale(side / 1400f, side / 1400f)
    target.graph.isolated.forEachIndexed { i, n ->
        val theta = i * TAUf / 6
        val p = Point(700f + 619 * sin(theta), 700f - 619 * cos(theta))
        if (labels) {
            val above = p.y < 700
            c.centered(n.toString(), Point(p.x, p.y + if (above) -24 else 42), index, orange)
        } else {
            c.drawCircle(p, 9f, ring)
            if (target.number == n) c.drawCircle(p, 6f, white)
        }
    }
    c.restore()
}

internal fun plate(c: Canvas, art: Gartvas, target: Selection) {
    c.clear(BwColors.abyss)
    art.snapshot().use { c.drawImage(it, 0f, 0f) }
    outside(c, target, labels = true)
    c.save()
    c.scale(side / 1400f, side / 1400f)
    val left = 1430f
    val right = 2025f
    val graph = target.graph
    c.drawString("Sextans", left - 4, 119f, title, white)
    c.drawString("Change one digit. Keep only primes.", left, 182f, text, white)
    c.drawString("How far can you go?", left, 225f, small, dim)
    val total = "%,d".format(Locale.US, graph.byNumber.size)
    c.drawString("$total connected", left, 276f, small, dim)
    c.drawCircle(left + 317, 266f, 8f, ring)
    c.drawString("${graph.isolated.size} isolated", left + 344, 276f, small, orange)
    c.drawLine(left, 322f, right, 322f, line)

    val prime = target.prime
    if (prime == null) {
        isolated(c, target.number, left)
        c.drawLine(left, 1086f, right, 1086f, line)
        c.drawString("All 53 changes give composite numbers.", left, 1154f, text, white)
        c.drawString("Each row tries a new digit in each place.", left, 1216f, small, dim)
        c.drawString("The cells show the smallest prime factors.", left, 1260f, small, dim)
        c.drawString("·   Same digit          –   Leading zero", left, 1325f, small, dim)
    } else if (prime.steps == 0) {
        c.drawString("Moves from ${prime.n}", left, 393f, text, white)
        c.drawString("Primes", right - text.measureTextWidth("Primes"), 393f, text, white)
        graph.rings.forEachIndexed { i, ring ->
            val y = 467f + i * 56
            val count = "%,d".format(Locale.US, ring.size)
            c.drawString(i.toString().padStart(2, '0'), left, y, index, orange)
            c.drawString(count, right - index.measureTextWidth(count), y, index, white)
        }
        c.drawLine(left, 1086f, right, 1086f, line)
        c.drawString("${target.number} is the smallest six-digit prime.", left, 1154f, text, white)
        c.drawString("Each ring takes one more move to reach.", left, 1216f, small, dim)
    } else {
        val routes = if (prime.routes == 1) "Unique shortest route" else "Shortest route ${target.choice} of ${prime.routes}"
        val moves = if (prime.steps == 1) "1 move" else "${prime.steps} moves"
        c.drawString(routes, left, 393f, text, white)
        c.drawString(moves, right - text.measureTextWidth(moves), 393f, text, white)

        val spacing = minOf(130f, 790f / prime.steps)
        val path = target.path
        for ((row, p) in path.withIndex()) {
            val y = 500f + row * spacing
            val before = path.getOrNull(row - 1)?.n?.toString()
            c.drawString(row.toString().padStart(2, '0'), left, y - 6, index, dim)
            p.n.toString().forEachIndexed { col, ch ->
                val edit = before != null && ch != before[col]
                val at = Point(left + 120 + col * 87, y)
                c.centered(ch.toString(), at, if (edit) changed else digit, if (edit) orange else white)
            }
        }
    }
    c.restore()
}

private fun isolated(c: Canvas, n: Int, left: Float) {
    c.drawString("No route to $n", left, 393f, text, white)
    for ((i, place) in places.withIndex()) {
        val x = left + 120 + i * 87
        c.centered((n / place % 10).toString(), Point(x, 486f), changed, orange)
        for (d in 0..9) {
            val y = 550f + d * 54
            if (i == 0) c.drawString(d.toString(), left, y, index, orange)
            val attempt = replaceDigit(n, place, d)
            val label = when {
                attempt == n -> "·"
                attempt < 100_000 -> "–"
                else -> smallestFactor(attempt).toString()
            }
            c.centered(label, Point(x, y), index, white)
        }
    }
}
