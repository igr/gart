package retro.tessera

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.tiling.Multigrid
import dev.oblac.gart.tiling.Rhomb
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect

/*
 * tessera - tiles that leave no gap and never repeat.
 *
 * a few sets of parallel lines lie over each other, each set turned a bit more. every point where
 * two lines cross is one tile, and its sides run square to the two lines. Multigrid in the lib
 * does that part, here i only colour them.
 *
 * nothing is 3d in here. the light only goes by the way a tile leans, and three tiles that lean
 * three ways look like a cube. the thinnest ones are red.
 *
 * four of them share the page, made from 4, 5, 7 and 9 sets of lines. 4 is all stars. with more
 * sets there are more shapes of tiles, and the wheel round the middle grows.
 *
 * run: ./gradlew :arts:retro:classes :arts:retro:writeClasspath -q
 *      java @arts/retro/build/classpath.txt -Dheadless=1 retro.tessera.TesseraKt
 *      -Dn=9 is one of them by itself
 */
private val ONE = pi("n", 0, 0..9)                // 4 to 9 is that one by itself. 0 is all four
private val SETS = if (ONE == 0) listOf(4, 5, 7, 9) else listOf(ONE) // 4 is eight pointed stars, 5 is penrose, 7 and 9 grow a wheel
private val ROWS = if (ONE == 0) 2 else 1
private val SIZE = pi("size", 1024 * ROWS, 256..16384)
private val SEED = pi("seed", 0)                  // 0 turns each one round its own point. any other is a patch from somewhere
private val EDGE = pf("edge", 0.05f, 0.01f..0.3f) // side of a tile against its picture
private val MIDX = pf("midx", 0.62f)
private val MIDY = pf("midy", 0.58f)
private val LOOK = ps("look", "cubes")            // cubes | flat | night
private val OUT = ps("out", "tessera")

private const val SS = 3
private const val FRAME = 40f / 1024f
private const val LINE = 0.0025f
private val LIGHT = Vec2.of(0.9f)

private val paper = RetroColors.white01
private val ink = RetroColors.black01
private val red = RetroColors.red01
private val amber = RetroColors.amber01

fun main(args: Array<String>) {
    val gart = Gart.of("tessera", SIZE, SIZE)
    val ss = gart.fitSupersample(SS)
    val big = gart.supersampled(ss)
    draw(big.canvas, big.d)
    val g = big.downsample(ss)

    gart.saveImage(g, OUT.ensureExtension())
    if (detectHeadlessFlags(args)) return

    // two rows are taller than my screen, so the window gets the page at half
    val view = if (SIZE > 1400 && SIZE % 2 == 0) g.downsample(2) else g
    gart.window(view.d).showImage(view)
}

private fun draw(c: Canvas, d: Dimension) {
    c.clear(paper)
    val frame = FRAME * d.wf
    val gap = frame / 2 // as wide as the frame it looked like four prints on a table
    val side = (d.wf - 2 * frame - (ROWS - 1) * gap) / ROWS
    SETS.forEachIndexed { i, sets ->
        val pane = Rect.makeXYWH(frame + i % ROWS * (side + gap), frame + i / ROWS * (side + gap), side, side)
        c.save()
        c.clipRect(pane, true)
        tile(c, sets, pane)
        c.restore()
    }
}

private fun tile(c: Canvas, sets: Int, pane: Rect) {
    val side = pane.width
    val mid = Point(pane.left + MIDX * side, pane.top + MIDY * side)
    val grid = if (SEED == 0) Multigrid.centered(sets) else Multigrid.random(sets, seededRandom(SEED))
    val tiles = grid.tiles(pane, EDGE * side, mid)

    tiles.forEach { c.drawPath(it.shape.path, fillOf(inkOf(it, sets))) }
    val line = strokeOf(if (LOOK == "night") paper else ink, LINE * side).apply { strokeJoin = PaintStrokeJoin.ROUND }
    tiles.forEach { c.drawPath(it.shape.path, line) }
}

private val shapes = when (LOOK) {
    "cubes" -> null
    "flat" -> listOf(Palette.of(red, paper), Palette.of(red, amber, paper), Palette.of(red, ink, amber, paper))
    "night" -> listOf(Palette.of(red, ink), Palette.of(red, amber, ink), Palette.of(red, amber, RetroColors.teal01, ink))
    else -> error("look must be cubes, flat or night")
}

private fun inkOf(t: Rhomb, sets: Int): Int {
    if (shapes != null) return shapes[sets / 2 - 2][t.rank]
    val lit = t.along.dot(LIGHT).let { it * it } // 1 leans into the light
    return if (t.rank == 0) lerpColor(red, amber, lit) else lerpColor(ink, paper, lit)
}
