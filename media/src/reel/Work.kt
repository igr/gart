package reel

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.fillOf
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

private const val WIDE = 900f
private const val TALL = 1110f     // a taller one gets under the buttons at the top
private const val NAME = 132f
private const val UNDER = 200f     // the name and the address, under the picture

/** The last card: the picture as a print on the paper, its name and where to find it. */
class Work(file: File, private val name: String, private val site: String) {
    private val source = Image.makeFromEncoded(file.readBytes())
    val d: Dimension

    init {
        val k = min(WIDE / source.width, TALL / source.height)
        // a whole number of grains, sand cuts it in them
        d = Dimension((source.width * k / GRAIN).roundToInt() * GRAIN, (source.height * k / GRAIN).roundToInt() * GRAIN)
    }

    private val small = Gartvas(d).also {
        it.canvas.drawImageRect(
            source, Rect.makeWH(source.width.toFloat(), source.height.toFloat()), Rect.makeWH(d.wf, d.hf),
            FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true,
        )
    }
    private val picture = small.snapshot()

    /** The picture in the size it has on the page, pixel by pixel. */
    val pixels = Gartmap(small)
    val rect = Rect.makeXYWH(((W - d.w) / 2).toFloat(), (H * MIDDLE - (d.h + UNDER) / 2).roundToInt().toFloat(), d.wf, d.hf)

    private val letters = font(FontFamily.Alice, NAME).measureTextWidth(name).let { font(FontFamily.Alice, min(NAME, NAME * 860f / it)) }
    private val print = font(FontFamily.SpaceMono, 27f)
    private val box = letters.measureText(name)
    private val nameX = W / 2f - box.left - box.width / 2
    private val nameY = rect.bottom + 138f
    private val siteY = nameY + 66f

    /** What the small lines step back from. */
    val things = listOf(rect, Rect.makeXYWH(nameX + box.left, nameY + box.top, box.width, box.height + 50f))

    fun draw(c: Canvas) {
        c.drawImage(picture, rect.left, rect.top)
        sign(c, 1f)
    }

    // the name comes up letter by letter, the address gets typed under it. done at 1
    fun sign(c: Canvas, done: Float) {
        if (done <= 0f) return
        var x = nameX
        name.forEachIndexed { i, ch ->
            val from = 0.5f * i / name.length
            val up = ease(ramp(from, from + 0.35f, done))
            c.drawString("$ch", x, nameY + (1f - up) * 26f, letters, fillOf(ink).apply { alpha = (255 * up).toInt() })
            x += letters.measureTextWidth("$ch")
        }
        val typed = site.take((site.length * ramp(0.45f, 0.95f, done)).toInt())
        val left = W / 2f - print.measureTextWidth(site) / 2
        c.drawString(typed, left, siteY, print, fillOf(rust))
        if (done < 1f && typed.isNotEmpty()) {
            c.drawRect(Rect.makeXYWH(left + print.measureTextWidth(typed) + 3f, siteY - 20f, 13f, 24f), fillOf(rust))
        }
    }
}
