package dev.oblac.gart

import dev.oblac.gart.brush.Brushes
import dev.oblac.gart.brush.drawBrush
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.pixels.contours
import dev.oblac.gart.reactiondiffusion.GrayScott
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.Rect

/**
 * ExampleContours: the lines of equal value in a grid of numbers, like heights on a map.
 * Left, noise - each line is a stroke of a flat nib.
 * Right, reaction-diffusion - the lines are closed at the edge, so each level can be filled,
 * the higher ones on top. Both grids are only 200 x 200, the lines are sharp at any size.
 *
 * Controls (focus the window):
 *   UP / DOWN  more / fewer lines        SPACE  other noise
 */
private const val N = 200

private val pal = Palette(0xFF1D4B49, 0xFF2F7F7A, 0xFFC8962B, 0xFFCA4D23)

private fun hills(seed: Int) = FloatArray(N * N) {
    val x = it % N / 200f
    val y = it / N / 200f
    SimplexNoise.noise(1.7f * x, 1.7f * y, seed.toFloat()) + 0.4f * SimplexNoise.noise(4f * x, 4f * y, seed + 0.5f)
}

private fun coral(): FloatArray {
    val rd = GrayScott(N, N, Du = 0.16f, Dv = 0.08f)
    val rnd = seededRandom(4)
    repeat(20) {
        val x = rnd.nextInt(N)
        val y = rnd.nextInt(N)
        rd.stampU(x, y, 5, 0.5f)
        rd.stampV(x, y, 5, 0.25f)
    }
    repeat(4000) { rd.step() }
    return FloatArray(N * N) { rd.displayValue(it % N, it / N) }
}

fun main(args: Array<String>) {
    val gart = Gart.of("contours", 1600, 800)
    val g = gart.gartvas()
    val c = g.canvas
    val coral = coral()
    var lines = 18
    var seed = 3

    fun draw() {
        c.clear(BwColors.warmPaper)

        val hills = hills(seed)
        val left = Rect.makeXYWH(40f, 40f, 720f, 720f)
        val rnd = seededRandom(1)
        for (i in 1..lines) {
            val t = i / (lines + 1f)
            val level = hills.min() + t * (hills.max() - hills.min())
            for (l in contours(hills, N, level, left)) c.drawBrush(l.toPath(), Brushes.nib(6f, 0.8f), pal.sample(t), rnd = rnd)
        }

        val right = Rect.makeXYWH(840f, 40f, 720f, 720f)
        val levels = (lines / 3).coerceAtLeast(1)
        for (i in 1..levels) {
            val t = i / (levels + 1f)
            val shape = PathBuilder(PathFillMode.EVEN_ODD)
            contours(coral, N, t * coral.max(), right, close = true).forEach { shape.addPath(it.toPath()) }
            val path = shape.detach()
            c.drawPath(path, fillOf(pal.sample(t)))
            c.drawPath(path, strokeOf(BwColors.inkBlack, 1f))
        }
        c.drawString("$lines lines, seed $seed", 40f, 786f, font(FontFamily.IBMPlexMono, 18f), fillOf(BwColors.inkBlack))
        c.drawString("$levels levels", 840f, 786f, font(FontFamily.IBMPlexMono, 18f), fillOf(BwColors.inkBlack))
    }

    draw()
    gart.saveImage(g)
    if (detectHeadlessFlags(args)) return

    var image = g.snapshot()
    gart.window().showImage { image }.onKey {
        when (it) {
            Key.KEY_UP -> lines = (lines + 3).coerceAtMost(42)
            Key.KEY_DOWN -> lines = (lines - 3).coerceAtLeast(3)
            Key.KEY_SPACE -> seed++
            else -> return@onKey
        }
        draw()
        image = g.snapshot()
    }
}
