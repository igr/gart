package reel

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.ofCenter
import dev.oblac.gart.gfx.paint
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.noise.SimplexNoise
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import kotlin.random.Random

private const val LETTER = 23f     // px, and bold. the thin letters of the card hold too little color
private const val WIDE = LETTER * 0.612f
private const val HIGH = LETTER * 1.02f
private const val OVER = 40f       // px, the typing starts over the page and ends under it
private const val DOWN = 0.80f     // of the change, the typing from top to bottom
private const val SWELL = 0.20f    // and one letter getting fat

/**
 * A line printer. The code types on down the page, over the words, but now a letter has the color of
 * the work under it. While the next rows are typed it gets fat, until it meets its neighbours and the
 * code is the picture.
 */
class Letters(private val cards: Cards, rng: Random) : Change {
    // turn is when it is typed, in rows. fat is the u where it starts to swell
    private class Letter(val text: String, val at: Point, val turn: Float, val fat: Float)

    private val r = cards.work.rect
    private val cols = (r.width / WIDE).toInt() + 1
    private val rows = (r.height / HIGH).toInt() + 1
    private val off = rng.nextFloat() * 100f

    private val letters = List(rows * cols) { i ->
        val row = i / cols
        val col = i % cols
        val at = Point(r.left + col * WIDE, r.top + row * HIGH)
        val lag = 0.5f + 0.5f * SimplexNoise.noise(at.x / 210f + off, at.y / 210f)  // so the front is not a ruler
        val code = cards.words.oneLine
        Letter("${code[i % code.length]}", at, row + col / cols.toFloat(), (at.y + OVER) / (H + 2 * OVER) * DOWN + 0.02f + 0.10f * lag)
    }

    private val g = Gartvas(Dimension(W, H))
    private val map = Gartmap(g)
    private val mono = font(FontFamily.SpaceMonoBold, LETTER)
    private val thin = fillOf(ink)
    private val fat = paint().apply {
        color = ink
        mode = PaintMode.STROKE_AND_FILL
        strokeJoin = PaintStrokeJoin.ROUND
    }

    override fun frame(m: Moment): IntArray {
        val c = g.canvas
        c.clear(paper)
        val line = -OVER + ramp(0f, DOWN, m.u) * (H + 2 * OVER)
        val turn = (line - r.top) / HIGH

        // the small lines grow behind the typing, and are all there a bit before the end
        val behind = -OVER + ramp(0f, DOWN + 0.12f, m.u) * (H + 340f)
        cards.field.draw(c, m) { i ->
            val y = cards.field.marks[i].y
            val there = ease(ramp(y, y + 260f, behind))
            if (y > line) cards.words.room[i] else Room(there, there) * cards.workRoom[i].at(1f)
        }
        c.save()
        c.clipRect(Rect.makeLTRB(0f, line, W.toFloat(), H.toFloat()))
        c.drawImage(cards.wordsSheet(m), 0f, 0f)
        c.restore()

        through(c, cards.workSheet) {
            c.clipRect(r)
            for (l in letters) {
                if (l.turn > turn) continue
                val k = smoothstep(l.fat, l.fat + SWELL, m.u)
                if (k < 1f) {
                    fat.strokeWidth = k * HIGH * 1.7f
                    c.drawString(l.text, l.at.x, l.at.y + HIGH * 0.78f, mono, if (k > 0f) fat else thin)
                }
                // a space has nothing to get fat, so a block closes it
                val b = 1.15f * ramp(0.55f, 1f, k)
                if (b > 0f) c.drawRect(Rect.ofCenter(Point(l.at.x + WIDE / 2, l.at.y + HIGH / 2), WIDE * b, HIGH * b), thin)
            }
        }

        if (line > r.top && line < r.bottom) {
            val col = ((turn - turn.toInt()) * cols).toInt()
            c.drawRect(Rect.makeXYWH(r.left + col * WIDE, r.top + turn.toInt() * HIGH, WIDE, HIGH), fillOf(rust))
        }
        cards.work.sign(c, ramp(0.80f, 0.995f, m.u))
        map.updatePixelsFromCanvas()
        return map.pixels
    }
}
