package insula

import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.strokeOf
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Font
import org.jetbrains.skia.Rect
import java.util.Locale
import kotlin.math.E

private val serif = font(FontFamily.Literata, 74f)
private val label = font(FontFamily.RethinkSans, 30f)
private val value = font(FontFamily.IBMPlexMono, 30f)
private val caption = font(FontFamily.IBMPlexMono, 25f)
private val answer = font(FontFamily.Literata, 51f)
private val white = fillOf(BwColors.paperWhite)
private val dim = fillOf(BwColors.stoneGray)
private val line = strokeOf(ink[OTHER], 1f)
private val outline = strokeOf(BwColors.stoneGray, 2f)
private val ring = strokeOf(BwColors.paperWhite, 2.5f)
private val shadow = strokeOf(BwColors.obsidian, 6f)
private val paints = ink.indices.map { fillOf(ink[it]) }

private fun Int.commas() = "%,d".format(Locale.US, this)

internal fun plate(c: Canvas, map: Gartmap, pair: Int, focus: Int, counts: IntArray) {
    c.clear(BwColors.obsidian)
    c.drawImage(map.image(), 60f, 60f)
    val x = focus % side
    val y = focus / side
    val left = 1120f
    val right = 1580f
    fun aligned(text: String, baseline: Float, font: Font = value) {
        c.drawString(text, right - font.measureTextWidth(text), baseline, font, white)
    }

    c.drawString("Insula", left, 125f, serif, white)
    aligned((pair * 2 * N).commas(), 94f)
    aligned("digits of π", 130f, caption)

    // a loupe over the square where the islands meet
    c.drawCircle(60.5f + x, 60.5f + y, 14f, shadow)
    c.drawCircle(60.5f + x, 60.5f + y, 14f, ring)
    val top = 182f
    for (j in -4..4) for (i in -7..7) {
        val cell = Rect.makeXYWH(left + 5 + (i + 7) * 30, top + (j + 4) * 30, 30f, 30f)
        val rgb = map.pixels[(y + j) * side + x + i]
        val paint = paints.firstOrNull { it.color == rgb }
        if (paint != null) c.drawRect(cell, paint)
        else fillOf(rgb).use { c.drawRect(cell, it) }
        if (i == 0 && j == 0 && rgb == ink[BLANK]) c.drawRect(cell, outline)
    }
    val done = counts[LINK] == 1
    val title = if (done || pair <= 3) "Pair ${pair.commas()}" else "Final gap"
    c.drawString(title, left, 497f, label, white)
    aligned("(%03d, %03d)".format(Locale.US, x, y), 497f, caption)

    fun row(baseline: Float, text: String, group: Int, count: Int = counts[group]) {
        if (group >= 0) {
            val swatch = Rect.makeXYWH(left, baseline - 22, 22f, 22f)
            c.drawRect(swatch, if (group == BLANK) outline else paints[group])
        }
        c.drawString(text, left + 42, baseline, label, white)
        aligned(count.commas(), baseline)
    }
    c.drawLine(left, 540f, right, 540f, line)
    if (done) {
        row(596f, "First island", FIRST)
        row(646f, "Second island", SECOND)
        row(696f, "Joining square", LINK)
    } else {
        val painted = cells - counts[BLANK]
        row(596f, "Pairs read", -1, pair)
        row(646f, "Repeat hits", -1, pair - painted)
        row(696f, "Painted", -1, painted)
    }
    c.drawLine(left, 727f, right, 727f, line)
    row(778f, "Connected", if (done) -1 else FIRST, counts[FIRST] + counts[SECOND] + counts[LINK])
    row(828f, "Other paint", OTHER)
    row(878f, "Untouched", BLANK)
    c.drawLine(left, 916f, right, 916f, line)
    c.drawString("Other paint / ${cells.commas()}", left, 972f, label, dim)
    val ratio = "%.6f".format(Locale.US, counts[OTHER].toDouble() / cells)
    val match = if (done && counts[OTHER] == (cells / E).toInt()) " ≈ 1/e" else ""
    c.drawString(ratio + match, left - 2, 1048f, answer, white)
}
