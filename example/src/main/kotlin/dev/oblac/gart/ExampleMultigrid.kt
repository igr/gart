package dev.oblac.gart

import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.lerpColor
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.tiling.Multigrid
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Rect

/**
 * ExampleMultigrid: tilings without gaps that never repeat, from sets of parallel lines.
 * Left, centered - the same all round its middle. One colour for each shape of tile.
 * Right, random - a part from anywhere. Lit by the way each tile leans, so it looks like cubes.
 *
 * Controls (focus the window):
 *   LEFT / RIGHT  fewer / more sets of lines (3 repeats, 5 is Penrose)
 *   SPACE         another random part
 */
private val pal = Palette(0xFFCA4D23, 0xFFCAA023, 0xFF237C6B, 0xFFEAD9A8)
private val light = Vec2.of(0.9f)

private fun Canvas.tiles(grid: Multigrid, area: Rect, color: (rank: Int, lit: Float) -> Int) {
    val tiles = grid.tiles(area, edge = 40f)
    save()
    clipRect(area, true)
    for (t in tiles) {
        val lean = t.along.dot(light)
        drawPath(t.shape.path, fillOf(color(t.rank, lean * lean)))
    }
    for (t in tiles) drawPath(t.shape.path, strokeOf(BwColors.inkBlack, 1.5f))
    restore()
}

fun main(args: Array<String>) {
    val gart = Gart.of("multigrid", 1600, 800)
    val g = gart.gartvas()
    val c = g.canvas
    var sets = 7
    var seed = 1

    fun draw() {
        c.clear(BwColors.warmPaper)
        val centered = Multigrid.centered(sets)
        val shapes = centered.shapes
        c.tiles(centered, Rect.makeXYWH(40f, 40f, 720f, 720f)) { rank, _ -> pal.sample(if (shapes == 1) 0f else rank / (shapes - 1f)) }
        c.tiles(Multigrid.random(sets, seededRandom(seed)), Rect.makeXYWH(840f, 40f, 720f, 720f)) { rank, lit ->
            if (rank == 0) lerpColor(pal[0], pal[1], lit) else lerpColor(BwColors.inkBlack, BwColors.warmPaper, lit)
        }
        c.drawString("$sets sets, $shapes shapes", 40f, 786f, font(FontFamily.IBMPlexMono, 18f), fillOf(BwColors.inkBlack))
        c.drawString("seed $seed", 840f, 786f, font(FontFamily.IBMPlexMono, 18f), fillOf(BwColors.inkBlack))
    }

    draw()
    gart.saveImage(g)
    if (detectHeadlessFlags(args)) return

    var image = g.snapshot()
    gart.window().showImage { image }.onKey {
        when (it) {
            Key.KEY_RIGHT -> sets = (sets + 1).coerceAtMost(15)
            Key.KEY_LEFT -> sets = (sets - 1).coerceAtLeast(3)
            Key.KEY_SPACE -> seed++
            else -> return@onKey
        }
        draw()
        image = g.snapshot()
    }
}
