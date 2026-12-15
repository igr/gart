package reel

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.WIDE_SCREEN_RATIO
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.math.shortSide
import java.io.File
import kotlin.math.pow

/**
 * reel - a tall video of a finished work, for instagram. it opens on the thank you card, only now it
 * says "made with code" and the code of the work types itself in around the words. then all of it
 * turns into the work, and back, so it loops. the picture is all it needs. the piece never runs.
 *
 * just reel cogs
 */
private val seed = pi("seed", 1)
private val img = ps("img", "arts/retro/cogs.png")
private val code = ps("code", "")    // the kotlin to show. empty looks for it by the name of the picture, "none" puts small lines there
private val title = ps("title", "")  // empty takes the name of the picture
private val say = ps("say", "made with code")
private val site = ps("site", "gart.work")
private val move = ps("move", "")    // one of the moves in main. empty lets the seed pick
private val out = ps("out", "")      // empty is output/reel/cogs-stir-1.mp4
private val at = ps("at", "")        // seconds, "0.5,3,4". stills in place of the video, a lot faster to look at

// seconds: the words, the change, the work, and back to the words
private val hold = pf("hold", 2f, 0.2f..20f)
private val go = pf("go", 4.6f, 1f..30f)
private val rest = pf("rest", 6f, 0f..60f)  // long, this is what they came for
private val back = pf("back", 1.3f, 0.2f..20f)
private val total = hold + go + rest + back

internal const val H = 1920
internal val W = shortSide(H, WIDE_SCREEN_RATIO)
private const val FPS = 30
private const val TYPING = 0.75f  // of the hold. the rest is to look at it

internal val paper = BwColors.oatPaper
internal val ink = BwColors.dark02
internal val rust = 0xFFA8402C.toInt()  // the rust of the igor pieces

/**
 * One moment of the reel. [round] goes 0..1 once and its end is its start, [u] is 0 on the words and
 * 1 on the work, [typed] is how much of the code is there.
 */
class Moment(val round: Float, val u: Float, val typed: Float)

private fun momentAt(t: Float) = Moment(
    round = t / total,
    u = when {
        t < hold -> 0f
        t < hold + go -> (t - hold) / go
        t < hold + go + rest -> 1f
        else -> 1f - (t - hold - go - rest) / back
    },
    typed = when {
        t < hold -> ramp(0f, hold * TYPING, t).pow(1.5f)  // the first lines slow, so you see its typed
        t < hold + go + rest -> 1f
        else -> 0f  // the way back ends on the first frame, and that one is only the words
    },
)

/** A way for the words to turn into the work. Only asked while it happens, u is never 0 or 1 here. */
fun interface Change {
    fun frame(m: Moment): IntArray
}

fun main() {
    val gart = Gart.of("reel", W, H, FPS)
    println(gart)

    val picture = File(img)
    val rng = seededRandom(seed)
    val moves = listOf("stir", "lines", "sand", "letters", "press", "split")
    val picked = moves.random(rng)  // always rolled, so move=sand does not move the rest
    val name = move.ifEmpty { picked }

    val field = Field(rng)
    val words = Words(say, sourceOf(picture, code), field, rng)
    val work = Work(picture, title.ifEmpty { picture.nameWithoutExtension }, site)
    val cards = Cards(field, words, work)
    val change = when (name) {
        "stir" -> Stir(cards, rng)
        "lines" -> Slits(cards, rng)
        "sand" -> Sand(cards, rng)
        "letters" -> Letters(cards, rng)
        "press" -> Press(cards, rng)
        "split" -> Split(cards, rng)
        else -> error("no such move: $name. there is ${moves.joinToString()}")
    }
    println("$name, seed $seed")

    val g = gart.gartvas()
    val m = Gartmap(g)
    fun frame(t: Float): IntArray {
        val now = momentAt(t)
        if (now.u > 0f && now.u < 1f) return change.frame(now)
        if (now.u <= 0f) cards.first(g.canvas, now) else cards.last(g.canvas, now)
        m.updatePixelsFromCanvas()
        return m.pixels
    }

    val file = File(out.ifEmpty { "output/reel/${picture.nameWithoutExtension}-$name-$seed.mp4" }).absoluteFile
    file.parentFile.mkdirs()
    if (at.isNotEmpty()) {
        at.split(",").map { it.trim().toFloat() }.forEach { t ->
            frame(t).copyInto(m.pixels)
            m.drawToCanvas()
            gart.saveImage(g, file.path.removeSuffix(".mp4") + "-%05.2f.png".format(t))
        }
        return
    }
    film(file, (total * FPS).toInt(), FPS) { frame(it / FPS.toFloat()) }
    println("%.1f s: $file".format(total))
}
