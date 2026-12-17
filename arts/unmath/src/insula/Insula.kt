package insula

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.pi
import dev.oblac.gart.math.smoothstep
import dev.oblac.gart.video.VideoRecorder
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.io.File
import kotlin.math.abs
import kotlin.math.pow

/*
 * insula. i read pi six digits at a time, starting with the 3.
 * 314 159, 265 358, 979 323 ... the first three digits give the column,
 * the next three give the row. (000, 000) is the top left. repeats change nothing.
 *
 * which drop makes the island around (314, 159) grow the most? only shared sides count.
 * i let pi fill the whole 1,000 by 1,000 sheet, then wind back to the biggest jump.
 * it takes 15,282,537 pairs (91,695,222 digits) to hit the last empty square.
 *
 * the biggest jump comes at pair 898,419, after 5,390,514 digits of pi.
 * lift the white square at (366, 756) and the island splits in two.
 *
 * yellow marks the 114,040 squares already connected to the first drop at (314, 159).
 * red marks the 110,626 squares that join it in one drop. in the replay these squares
 * change from blue to red when the white square fills the gap. yellow stays yellow.
 *
 * the oldest square on the red island is (510, 582). pi picked it on pair 9,
 * just eight drops after the first yellow square. that's digits 49 to 54 of pi,
 * counting the initial 3 as digit 1.
 * it takes another 898,410 drops for the two islands to meet.
 *
 * together they cover 114,040 + 1 + 110,626 = 224,667 squares.
 * the 407,454 untouched squares stay dark. all the other painted squares are blue.
 *
 * i only noticed the coincidences afterwards. the fraction of the whole sheet
 * painted blue matches the first six decimal places of 1/e.
 *
 *     592,546 painted - 224,667 connected = 367,879 blue
 *     367,879 / 1,000,000 = 0.367879
 *                     1/e = 0.36787944117...
 *
 * the white square gives me the same number. i put its coordinates side by side,
 * add the two coordinates, then add one for the square itself.
 *
 *     366756 + 366 + 756 + 1 = 367879
 *
 * i checked all one million squares. only (366, 756) gives 367879.
 * there's a reason. the sum is 1001x + 2y + 1. changing x by an odd number
 * flips the parity. raising x by two adds 2,002. y can undo at most 1,998.
 *
 * both 314159, the first six digits of pi, and 367879, the blue count, are prime.
 *
 * the still keeps one pixel per square. -Dframes=450 replays the first 898,419 pairs.
 */

internal const val BLANK = 0
internal const val OTHER = 1
internal const val FIRST = 2
internal const val SECOND = 3
internal const val LINK = 4
internal val ink = Palette.of(
    BwColors.nightTeal, 0xff2a7094.toInt(), 0xffffcf63.toInt(), 0xffff6845.toInt(), BwColors.paperWhite
)

private fun Island.paint(pixels: IntArray, pair: Int, wave: Float): IntArray {
    val counts = IntArray(ink.size)
    for (i in pixels.indices) {
        val group = when {
            painted[i] > pair -> BLANK
            joined[i] > pair -> OTHER
            i == best.at -> LINK
            joined[i] == best.pair -> SECOND
            else -> FIRST
        }
        counts[group]++
        pixels[i] = if (group == SECOND && wave < 1f) {
            val front = wave * (distanceLimit + 130) - distance[i]
            lerpColor(ink[SECOND], ink[LINK], .85f * (1 - smoothstep(0f, 130f, abs(front))))
        } else ink[group]
    }
    return counts
}

private fun Island.pairAt(t: Float): Int {
    if (t < .15f) return 1 + (t * 20).toInt()
    if (t >= .68f) return best.pair
    // slow down for the last few thousand pairs, when the islands get big
    val u = ((t - .15f) / .46f).coerceIn(0f, 1f).toDouble()
    return 3 + ((best.pair - 4) * (1 - (1 - u * u).pow(5))).toInt()
}

fun main(args: Array<String>) {
    val frames = pi("frames", 0, 0..1800)
    val island = Island().apply { draw(piDigits()) }
    val jump = island.best
    println("${island.last} pairs to fill the sheet. ${island.last * 2 * N} digits")
    println("pair ${jump.pair} at (${jump.at % side}, ${jump.at / side})")
    println("${jump.painted} painted, ${jump.before + jump.gain} connected, ${jump.painted - jump.before - jump.gain} outside")

    val folder = root.resolve("output").resolve("insula")
    folder.mkdirs()
    val gart = Gart.of("insula", 1640, 1120, 30)
    val g = gart.gartvas()
    Gartmap(Dimension(side, side)).use { map ->
        fun frame(t: Float) {
            val pair = island.pairAt(t)
            val counts = island.paint(map.pixels, pair, smoothstep(.68f, .84f, t))
            val focus = if (pair <= 3) island.painted.indexOf(pair) else jump.at
            plate(g.canvas, map, pair, focus, counts)
        }

        if (frames == 0) {
            frame(1f)
            gart.saveImage(map.image(), folder.resolve("insula.png").path)
            gart.saveImage(g, folder.resolve("plate.png").path)
            if (!detectHeadlessFlags(args)) gart.window().showImage(g)
        } else {
            require(frames >= 2)
            val movie = VideoRecorder(g.d.w, g.d.h, 30)
            try {
                Bitmap().use { bmp ->
                    bmp.allocPixels(ImageInfo(g.d.w, g.d.h, ColorType.RGBA_8888, ColorAlphaType.PREMUL))
                    repeat(frames) { i ->
                        frame(i.toFloat() / (frames - 1))
                        check(g.canvas.readPixels(bmp, 0, 0))
                        movie.writeFrame(bmp.peekPixels()!!.buffer.bytes)
                    }
                }
                File(folder, "insula.mp4").writeBytes(movie.finish())
            } finally {
                movie.close()
            }
        }
    }
}
