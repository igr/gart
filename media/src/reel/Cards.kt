package reel

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartvas
import dev.oblac.gart.gfx.paint
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image

/** The two cards and the field under both. */
class Cards(val field: Field, val words: Words, val work: Work) {
    val workRoom = field.room(work.things)

    // what lies on the cards, with no paper under it, to cut up. the way back has no code on it
    private val withCode by lazy { sheet { words.draw(it, 1f) } }
    private val noCode by lazy { sheet { words.draw(it, 0f) } }
    val workSheet by lazy { sheet { work.draw(it) } }

    fun wordsSheet(m: Moment): Image = if (m.typed < 1f) noCode else withCode

    private fun sheet(draw: (Canvas) -> Unit): Image = Gartvas(Dimension(W, H)).also { draw(it.canvas) }.snapshot()

    fun first(c: Canvas, m: Moment) {
        c.clear(paper)
        field.draw(c, m) { words.room[it] }
        words.draw(c, m.typed)
    }

    fun last(c: Canvas, m: Moment) {
        c.clear(paper)
        field.draw(c, m) { workRoom[it] }
        work.draw(c)
    }
}

private val onlyThere = paint().apply { blendMode = BlendMode.SRC_IN }

// all the holes as one shape and the sheet once behind it. hole by hole the soft edges of the
// letters add up and the code goes bold
internal fun through(c: Canvas, sheet: Image, holes: () -> Unit) {
    c.saveLayer(null, null)
    holes()
    c.drawImage(sheet, 0f, 0f, onlyThere)
    c.restore()
}
