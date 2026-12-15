package reel

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.argb
import dev.oblac.gart.color.blue
import dev.oblac.gart.color.chromaOf
import dev.oblac.gart.color.green
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.color.red
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.center
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.math.between
import dev.oblac.gart.math.lerp
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

private const val DEEP = 7       // splits. the last blocks are about 7 px
private const val REAL = 5       // down to here a block has a real color of the work. means are mud when they are big
private const val BEAT = 0.093f  // of the change, from one split to the next
private const val FLAT = 5.0     // a block this even does not split again

/**
 * One loud color of the work floods the page and draws back to the size of the picture. It splits in
 * four, the four split again, on a beat, but only where there is something to see. The small print
 * counts them. At the end the blocks are the picture.
 */
class Split(private val cards: Cards, rng: Random) : Change {
    private class Block(val r: Rect, val from: Int, val color: Int, val last: Boolean, val lag: Float)

    private val work = cards.work
    private val r = work.rect
    private val g = Gartvas(Dimension(W, H))
    private val map = Gartmap(g)
    private val small = font(FontFamily.SpaceMono, 27f)
    private val gaps = listOf(0f, 16f, 12f, 8f, 5f, 3f, 2f, 1f)  // px of paper round a block, for every level
    private val start = Point(r.left + rng.between(0.15f, 0.85f) * r.width, r.top + rng.between(0.15f, 0.85f) * r.height)
    private val levels = List(DEEP + 1) { ArrayList<Block>() }

    init {
        cut(IRect.makeLTRB(0, 0, work.d.w, work.d.h), 0, paper, rng)
    }

    private fun beat(level: Int) = 0.165f + BEAT * level

    private fun cut(box: IRect, level: Int, parent: Int, rng: Random) {
        val n = box.width * box.height
        if (n <= 0) return
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var squares = 0L
        for (y in box.top until box.bottom) for (x in box.left until box.right) {
            val c = work.pixels[x, y]
            sumR += red(c)
            sumG += green(c)
            sumB += blue(c)
            squares += red(c) * red(c) + green(c) * green(c) + blue(c) * blue(c)
        }
        val mean = listOf(sumR, sumG, sumB).map { it.toDouble() / n }
        val rough = sqrt(max(0.0, squares.toDouble() / n - mean.sumOf { it * it }))
        val color = when (level) {
            0 -> loud(box, 40, rng)
            in 1..REAL -> loud(box, if (level < 3) 2 else 1, rng)
            else -> argb(255, mean[0].toInt(), mean[1].toInt(), mean[2].toInt())
        }
        val at = Rect.makeLTRB(r.left + box.left, r.top + box.top, r.left + box.right, r.top + box.bottom)
        val lag = hypot(at.left + at.width / 2 - start.x, at.top + at.height / 2 - start.y) / hypot(r.width, r.height)
        val last = level == DEEP || rough < FLAT
        levels[level] += Block(at, parent, color, last, lag)
        if (last) return

        val mx = (box.left + box.right) / 2
        val my = (box.top + box.bottom) / 2
        cut(IRect.makeLTRB(box.left, box.top, mx, my), level + 1, color, rng)
        cut(IRect.makeLTRB(mx, box.top, box.right, my), level + 1, color, rng)
        cut(IRect.makeLTRB(box.left, my, mx, box.bottom), level + 1, color, rng)
        cut(IRect.makeLTRB(mx, my, box.right, box.bottom), level + 1, color, rng)
    }

    // the most colorful of a few px
    private fun loud(box: IRect, tries: Int, rng: Random): Int =
        List(tries) { work.pixels[rng.nextInt(box.left, box.right), rng.nextInt(box.top, box.bottom)] }.maxBy { chromaOf(it) }

    override fun frame(m: Moment): IntArray {
        val c = g.canvas
        c.clear(paper)
        if (m.u < beat(1)) flood(c, m) else blocks(c, m)
        if (m.u > 0.225f && m.u < 0.84f) count(c, m.u)
        work.sign(c, ramp(0.84f, 0.998f, m.u))
        map.updatePixelsFromCanvas()
        return map.pixels
    }

    // out from the middle over all of the page, then back to the size of the work
    private fun flood(c: Canvas, m: Moment) {
        val grow = ease(ramp(0f, 0.11f, m.u))
        val back = ease(ramp(0.12f, 0.225f, m.u))
        cards.field.draw(c, m) { if (back > 0f) cards.workRoom[it] else cards.words.room[it] }
        if (back <= 0f) c.drawImage(cards.wordsSheet(m), 0f, 0f)
        val mid = r.center()
        val box = Rect.makeLTRB(
            lerp(lerp(mid.x, 0f, grow), r.left, back), lerp(lerp(mid.y, 0f, grow), r.top, back),
            lerp(lerp(mid.x, W.toFloat(), grow), r.right, back), lerp(lerp(mid.y, H.toFloat(), grow), r.bottom, back),
        )
        c.drawRect(box, fillOf(levels[0][0].color))
    }

    private fun blocks(c: Canvas, m: Moment) {
        cards.field.draw(c, m) { cards.workRoom[it] }
        val close = 1f - ease(ramp(0.86f, 0.96f, m.u))
        val pen = fillOf(ink)
        for (level in 1..DEEP) for (b in levels[level]) {
            val from = beat(level) + 0.03f * b.lag
            val v = ease(ramp(from, from + 0.055f, m.u))
            if (v <= 0f && level > 1) continue  // the block it comes from is still whole
            val gap = gaps[level] * v * close / 2
            pen.color = lerpColor(b.from, b.color, v)
            c.drawRect(Rect.makeLTRB(b.r.left + gap, b.r.top + gap, b.r.right - gap, b.r.bottom - gap), pen)
        }
        // the last blocks are still blocks, the picture comes up over them
        val sharp = ramp(0.88f, 0.98f, m.u)
        if (sharp <= 0f) return
        c.saveLayer(null, fillOf(ink).apply { alpha = (255 * sharp).toInt() })
        c.clipRect(r)
        work.draw(c)
        c.restore()
    }

    private fun count(c: Canvas, u: Float) {
        val n = (0..DEEP).filter { u >= beat(it) }.sumOf { level -> levels[level].count { it.last || u < beat(level + 1) } }
        val print = if (n == 1) "1 block" else "$n blocks"
        c.drawString(print, W / 2f - small.measureTextWidth(print) / 2, r.bottom + 78f, small, fillOf(rust))
    }
}
