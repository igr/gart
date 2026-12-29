package bubbles.holes

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.gfx.addCircle
import dev.oblac.gart.gfx.shrink
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.pack.simpleCirclePacker
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.PathBuilder

private val size = pi("size", 1024, 256..16384)  // px a side. holes-print.sweep makes it big
private val seed = pi("seed", 422) // rolls all four packings
private val out = ps("out", "holes")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("holes", size, size)
    println(gart)

    val g = gart.gartvas()
    g.canvas.scale(size / 1024f, size / 1024f)
    draw(g.canvas, Dimension(1024, 1024))

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private val pal = Palettes.cool97
//private val pal = Palettes.cool111

private fun draw(c: Canvas, d: Dimension) {
    c.clear(pal[0])

    val r = d.rect
    val box = d.rect.shrink(20f)
    val rnd = seededRandom(seed)
    repeat(pal.size - 1) {
        val path = PathBuilder()
        val templates = simpleCirclePacker(
            r,
            attempts = 800_000,
            minRadius = 20f, maxRadius = 60f,
            growth = 2,
            padding = 10,
            rnd = rnd,
            isInside = { it.isInsideOf(box) }
        )
        templates.forEach {
            path.addCircle(it)
        }
        c.clipPath(path.detach(), ClipMode.INTERSECT, true)
        c.clear(pal[it + 1])
    }
}
