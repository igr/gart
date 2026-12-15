package reel

import code.TokenType
import code.tokenizeKotlin
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.math.smoothstep
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import java.io.File
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

private const val LETTERS = 340f
private const val WIDEST = 760f    // px, the longest row of words. the code needs some page too
internal const val MIDDLE = 0.455f // of the height, both cards. instagram puts its buttons and the caption over the bottom
private const val SMALL = 27f

private const val CODE = 24.5f     // space mono is 0.612 wide, so a letter is 15 px and the page holds 66 of them
private const val STEP = 15f
private const val ROW = 31f
private const val NEAR = 90f       // this far from the words the letters have their full size

private val comment = BwColors.stoneDark

/**
 * The first card. Big words on an empty page, then the code of the work types itself in around them.
 * The letters get smaller near the words and end as dots, like the small lines do. The small print
 * counts them. Without code it is the small lines.
 */
class Words(text: String, source: File?, private val field: Field, rng: Random) {
    private class Letter(val text: String, val at: Point, val size: Float, val pen: Paint)

    private val rows = text.split(" ").let { w ->
        if (w.size <= 3) w else w.chunked(ceil(w.size / 3f).toInt()).map { it.joinToString(" ") }
    }
    private val letters = run {
        val probe = font(FontFamily.Alice, 100f)
        font(FontFamily.Alice, min(LETTERS, 100f * WIDEST / rows.maxOf { probe.measureTextWidth(it) }))
    }
    private val small = font(FontFamily.SpaceMono, SMALL)
    private val mono = font(FontFamily.SpaceMono, CODE)

    private val boxes = rows.map { letters.measureText(it) }
    private val bases = rows.mapIndexed { i, _ ->
        val lead = letters.size * 0.86f
        val top = H * MIDDLE - lead * (rows.size - 1) / 2 + letters.size * 0.30f
        Point(W / 2f - boxes[i].left - boxes[i].width / 2, top + i * lead)
    }
    private val wordRects = rows.indices.map { i ->
        val b = boxes[i]
        Rect.makeXYWH(bases[i].x + b.left, bases[i].y + b.top, b.width, b.height)
    }

    private val listing = source?.readLines().orEmpty()
    private val count = if (listing.isNotEmpty()) listing.size else field.marks.count { p -> wordRects.all { distanceTo(it, p) > CLEAR } }
    private val printRect = small.measureTextWidth(print(1f)).let { Rect.makeXYWH(W / 2f - it / 2, wordRects.last().bottom + 64f, it, 22f) }

    private fun print(typed: Float): String {
        if (listing.isEmpty()) return "$count small lines, not one drawn by hand"
        val n = (count * typed).roundToInt()
        return if (n == 0) "" else "$n".padStart("$count".length) + " lines of kotlin, not one drawn by hand"
    }

    /** What the small lines step back from. */
    val things = wordRects + printRect

    // the imports tell nothing
    private val code = listing.drop(listing.indexOfLast { it.startsWith("import ") || it.startsWith("package ") } + 1)

    /** All of the code in one line, to write something else with it. */
    val oneLine: String = code.joinToString(" ") { it.trim() }.replace(Regex("\\s+"), " ").ifBlank { "$text " }

    private val codeLetters = if (listing.isEmpty()) emptyList() else typeset(excerpt(rng))

    /** What is left of every small line on this card. With code on the page there is no place for any. */
    val room: List<Room> = if (listing.isEmpty()) field.room(things) else field.marks.map { Room(0f, 0f) }

    // main is the same everywhere. a long file starts at one of its other functions, another one for
    // every seed
    private fun excerpt(rng: Random): List<String> {
        val fits = ((H - 2 * FRAME) / ROW).toInt()
        val body = code.dropWhile { it.isBlank() }
        val starts = body.indices.filter { i ->
            val opens = listOf("/**", "fun ", "private fun ").any { body[i].startsWith(it) }
            opens && !body[i].startsWith("fun main") && i + fits <= body.size
        }
        val from = if (starts.isEmpty()) 0 else starts.random(rng)
        return body.drop(from).take(fits)
    }

    private fun typeset(lines: List<String>): List<Letter> = buildList {
        val pens = mapOf(TokenType.KEYWORD to fillOf(rust), TokenType.COMMENT to fillOf(comment))
        val plain = fillOf(ink)
        tokenizeKotlin(lines).forEachIndexed { row, tokens ->
            var col = 0
            for (token in tokens) for (ch in token.text) {
                val at = Point(FRAME + col * STEP, FRAME + (row + 0.75f) * ROW)
                col++
                if (ch.isWhitespace() || at.x + STEP > W - FRAME) continue
                val far = things.minOf { distanceTo(it, Point(at.x + STEP / 2, at.y - CODE * 0.3f)) }
                if (far < CLEAR) continue
                add(Letter("$ch", at, smoothstep(CLEAR, CLEAR + NEAR, far), pens[token.type] ?: plain))
            }
        }
    }

    fun draw(c: Canvas, typed: Float) {
        rows.forEachIndexed { i, s -> c.drawString(s, bases[i].x, bases[i].y, letters, fillOf(ink)) }
        c.drawString(print(typed), printRect.left, printRect.top + 20f, small, fillOf(rust))

        val shown = codeLetters.take((codeLetters.size * typed).roundToInt())
        for (l in shown) {
            if (l.size < 0.2f) {
                c.drawCircle(l.at.x + STEP / 2, l.at.y - CODE * 0.3f, WEIGHT / 2, l.pen)
                continue
            }
            c.save()
            c.translate(l.at.x + STEP / 2, l.at.y - CODE * 0.3f)
            c.scale(l.size, l.size)
            c.drawString(l.text, -STEP / 2, CODE * 0.3f, mono, l.pen)
            c.restore()
        }
        if (typed < 1f && shown.isNotEmpty()) {
            val last = shown.last().at
            c.drawRect(Rect.makeXYWH(last.x + STEP + 2f, last.y - CODE * 0.78f, STEP - 2f, CODE), fillOf(rust))
        }
    }
}

/**
 * The kotlin file of a picture: [asked] if it is a path, nothing if it is "none". Else the file next
 * to it with the same name, or the one the name starts with (quilt-star.png is in Quilt.kt).
 */
internal fun sourceOf(picture: File, asked: String): File? {
    if (asked == "none") return null
    if (asked.isNotEmpty()) return File(asked).also { require(it.isFile) { "no code at $asked" } }
    fun plain(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    val name = plain(picture.nameWithoutExtension)
    val files = File(picture.absoluteFile.parentFile, "src").walk().filter { it.extension == "kt" }.toList()
    val found = files.filter { name.startsWith(plain(it.nameWithoutExtension)) && it.nameWithoutExtension.length > 3 }
        .maxByOrNull { it.nameWithoutExtension.length }
    if (found == null) println("no code found for ${picture.name}, small lines go around the words. code=<file> sets it")
    return found
}
