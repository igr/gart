package reel

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.space.ColorOKLAB
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.math.rndb
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.vector.Vec3
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import kotlin.random.Random

private const val INKS = 5          // passes, at most
private const val ALIKE = 0.012f    // two inks nearer than this are one
private const val THIN = 0.03f      // less of the picture than this is no ink, its the soft edge between two others
private const val BAR = 118f        // px
private const val PRESSING = 0.86f  // of the change, all the passes
private const val TEETH = 90        // the dry side of the bar, in steps
private const val ROUGHLY = 0xFFFCFCFC.toInt()  // colors that differ less than this are looked up once

/**
 * A bar of ink goes over the page, back, and over it again. Every time it leaves one color of the
 * work, the biggest first and the smallest last, like a screen print. The first one takes the words
 * along. The way back is one pass, all of them in a second was a flicker.
 */
class Press(private val cards: Cards, rng: Random) : Change {
    private class Plate(val color: Int, val sheet: Image)

    private val work = cards.work
    private val g = Gartvas(Dimension(W, H))
    private val map = Gartmap(g)
    private val down = rng.rndb()  // the first pass. the next ones take turns
    private val off = rng.nextFloat() * 100f
    private val plates = plates(rng)

    private fun plates(rng: Random): List<Plate> {
        val px = work.pixels.pixels
        val labs = HashMap<Int, Vec3>()
        fun labOf(color: Int) = labs.getOrPut(color and ROUGHLY) { lab(color) }

        var inks = inksOf(List(4000) { labOf(px.random(rng)) }, INKS, ALIKE)
        while (true) {
            val near = HashMap<Int, Int>()
            val inkOf = IntArray(px.size) { i -> near.getOrPut(px[i] and ROUGHLY) { inks.indices.minBy { far(inks[it], labOf(px[i])) } } }
            val share = IntArray(inks.size)
            inkOf.forEach { share[it]++ }
            val least = share.indices.minBy { share[it] }
            if (share[least] <= px.size * THIN && inks.size > 2) {
                inks = inks - inks[least]
                continue
            }
            return share.indices.filter { share[it] > 0 }.sortedByDescending { share[it] }.map { k ->
                val sheet = Gartmap(work.d)
                for (i in px.indices) if (inkOf[i] == k) sheet.pixels[i] = px[i]
                Plate(inks[k].let { ColorOKLAB(it.x, it.y, it.z).toColor4f().toColor() }, sheet.image())
            }
        }
    }

    private fun goesDown(pass: Int) = down == (pass % 2 == 0)

    // the front of the bar. it comes from outside the page and leaves it
    private fun front(pass: Int, t: Float): Float {
        val way = -30f + smoothstep(0f, 1f, t) * (H + 2 * BAR + 60f)
        return if (goesDown(pass)) way else H - way
    }

    // the part of the page behind it
    private fun behind(pass: Int, front: Float) =
        if (goesDown(pass)) Rect.makeLTRB(0f, 0f, W.toFloat(), front) else Rect.makeLTRB(0f, front, W.toFloat(), H.toFloat())

    private fun ahead(pass: Int, front: Float) =
        if (goesDown(pass)) Rect.makeLTRB(0f, front, W.toFloat(), H.toFloat()) else Rect.makeLTRB(0f, 0f, W.toFloat(), front)

    private fun bar(c: Canvas, top: Float, goesDown: Boolean, color: Int, pass: Int) {
        val pen = fillOf(color)
        val wide = W / TEETH.toFloat()
        c.drawRect(Rect.makeXYWH(0f, top, W.toFloat(), BAR), pen)
        for (i in 0 until TEETH) {
            val x = i * W / TEETH.toFloat()
            val dry = 46f * (0.5f + 0.5f * SimplexNoise.noise(x / 60f + off, pass * 9f)) + 10f * (0.5f + 0.5f * SimplexNoise.noise(x / 14f, off + pass))
            c.drawRect(Rect.makeXYWH(x, if (goesDown) top - dry else top + BAR, wide + 0.5f, dry), pen)
        }
    }

    override fun frame(m: Moment): IntArray {
        if (m.typed < 1f) wipe(g.canvas, m) else print(g.canvas, m)
        map.updatePixelsFromCanvas()
        return map.pixels
    }

    private fun print(c: Canvas, m: Moment) {
        c.clear(paper)
        val each = PRESSING / plates.size
        val first = front(0, ramp(0f, each, m.u))
        cards.field.draw(c, m) { i ->
            val y = cards.field.marks[i].y
            val passed = if (down) first - y else y - first
            val there = ease(ramp(BAR, BAR + 240f, passed))
            if (passed < 0f) cards.words.room[i] else Room(there, there) * cards.workRoom[i].at(1f)
        }
        c.save()
        c.clipRect(ahead(0, first))
        c.drawImage(cards.wordsSheet(m), 0f, 0f)
        c.restore()

        plates.forEachIndexed { pass, plate ->
            val t = ramp(each * pass, each * (pass + 1), m.u)
            if (t <= 0f) return@forEachIndexed
            val front = front(pass, t)
            c.save()
            c.clipRect(behind(pass, front))
            c.drawImage(plate.sheet, work.rect.left, work.rect.top)
            c.restore()
            if (t < 1f) bar(c, if (goesDown(pass)) front - BAR else front, goesDown(pass), plate.color, pass)
        }
        work.sign(c, ramp(0.80f, 0.995f, m.u))
    }

    private fun wipe(c: Canvas, m: Moment) {
        val top = -BAR - 60f + ease(1f - m.u) * (H + 2 * BAR + 120f)
        cards.last(c, m)
        c.save()
        c.clipRect(Rect.makeLTRB(0f, 0f, W.toFloat(), top))
        c.clear(paper)
        cards.field.draw(c, m) { cards.words.room[it] }
        c.drawImage(cards.wordsSheet(m), 0f, 0f)
        c.restore()
        bar(c, top, true, plates.last().color, 3)
    }
}
