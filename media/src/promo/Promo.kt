package promo

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.WIDE_SCREEN_RATIO
import dev.oblac.gart.math.longSide
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * promo - a finished work as a print on a wall, to post. it hangs there at the size it really has, and
 * comes out once for every place to post it. the picture is all it needs, the piece never runs.
 *
 * just promo tower02                  one sheet with all the rooms, to pick from
 * just promo tower02 room=brutalist   the pictures
 */
private val img = ps("img", "arts/pixelmania/tower02.png")
private val room = ps("room", "")            // one of the rooms. empty makes the sheet
private val size = pf("size", 18f, 6f..19f)  // inches, the long side. 18 is the largest in the shop, at 20 it hits the lamps
private val out = ps("out", "output/promo")  // a folder

/** The places to post. [eye] is how far down the picture the middle of the print goes. */
enum class Format(w: Int, ratio: Float, val eye: Float) {
    FEED(1080, 5f / 4, 0.48f),               // instagram, and the story too
    STORY(1080, WIDE_SCREEN_RATIO, 0.47f),
    PIN(1000, 3f / 2, 0.5f),                 // pinterest
    SQUARE(1080, 1f, 0.44f);                 // everybody else

    val d = Dimension(w, longSide(w, ratio))
}

fun main() {
    val gart = Gart.of("promo", Format.FEED.d)
    println(gart)

    val file = File(img)
    val work = file.nameWithoutExtension
    val art = Image.makeFromEncoded(file.readBytes())
    val long = max(art.width, art.height)
    if (long < 500) println("the picture is only $long px, the print needs about 500. it will look soft")
    File(out).mkdirs()

    if (room.isEmpty()) {
        gart.saveImage(sheet(art), "$out/$work-rooms.png")
        println("now pick one: room=" + rooms.joinToString(" | ") { it.name })
        return
    }
    val wall = Wall(rooms.find { it.name == room } ?: error("no such room: $room. there is ${rooms.joinToString { it.name }}"))
    Format.entries.forEach { gart.saveImage(wall.hang(art, size, it).photo, "$out/$work-$room-${it.name.lowercase()}.png") }
}

// ---- the sheet, only to pick from ----

private const val COLS = 4
private const val GAP = 24f
private const val LABEL = 44f

private fun sheet(art: Image): Gartvas {
    val tw = Format.FEED.d.wf / 2
    val th = Format.FEED.d.hf / 2
    val rows = (rooms.size + COLS) / COLS  // one more than the rooms, the last is the work itself
    val g = Gartvas.of(COLS * (tw + GAP) + GAP, rows * (th + LABEL + GAP) + GAP)
    val c = g.canvas
    val letters = font(FontFamily.SpaceMono, 26f)
    val small = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)
    c.clear(BwColors.pureWhite)

    fun tile(i: Int, name: String, picture: Image, high: Float) {
        val x = GAP + i % COLS * (tw + GAP)
        val y = GAP + i / COLS * (th + LABEL + GAP)
        c.drawImageRect(picture, Rect.makeWH(picture.width.toFloat(), picture.height.toFloat()), Rect.makeXYWH(x, y, high * picture.width / picture.height, high), small, null, true)
        c.drawString(name, x, y + th + 32f, letters, fillOf(BwColors.dark02))
    }
    rooms.forEachIndexed { i, room ->
        val hung = Wall(room).hang(art, size, Format.FEED)
        tile(i, "${room.name}, ${(hung.lost * 100).roundToInt()}% lost", hung.photo.snapshot(), th)
    }
    tile(rooms.size, "the work", art, minOf(th, tw * art.height / art.width))
    return g
}
