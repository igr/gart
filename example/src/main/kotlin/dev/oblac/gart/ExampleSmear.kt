package dev.oblac.gart

import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.flow2.VectorField
import dev.oblac.gart.flow2.VectorGrid
import dev.oblac.gart.flow2.bake
import dev.oblac.gart.flow2.plus
import dev.oblac.gart.flow2.smear
import dev.oblac.gart.font.FontFamily
import dev.oblac.gart.font.font
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.noise.SimplexNoise
import dev.oblac.gart.vector.MutableVec2
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Image
import kotlin.math.abs
import kotlin.math.pow

/**
 * ExampleSmear: noise smeared along a flow field, so the whole page shows the flow.
 * Left, fine noise with a shine where the flow runs across the light - brushed metal.
 * Right, the same flow with coarse noise - bands like ink in water.
 *
 * Controls (focus the window):
 *   UP / DOWN     longer / shorter streaks
 *   LEFT / RIGHT  smaller / bigger specks on the right side
 *   SPACE         another flow
 */
private const val SIDE = 720
private const val MARGIN = 170f // the streaks run off the page, so the flow has to go on there

private val d = Dimension(SIDE, SIDE)
private val copper = Palette(0xFF2A1712, 0xFF7A3A1E, 0xFFCA6A34, 0xFFEFC08A, 0xFFFFF2DC)
private val ink = Palette.of(BwColors.inkBlack, BwColors.warmPaper)
private val light = Vec2.of(0.1f)

private fun flow(seed: Int): VectorGrid {
    val drift = VectorField.curl({ x, y -> 130f * SimplexNoise.noise(x / 420f, y / 420f, seed.toFloat()) })
    val whirls = VectorField.vortex(460f, 290f, spin = 1.6f, reach = 130f) + VectorField.vortex(160f, 530f, spin = -1.3f, reach = 100f)
    return (drift + whirls).bake(d, 3f, MARGIN)
}

private fun picture(color: (x: Int, y: Int) -> Int): Image {
    val g = Gartvas(d)
    Gartmap(g).use { b ->
        for (y in 0 until d.h) for (x in 0 until d.w) b[x, y] = color(x, y)
        b.drawToCanvas()
    }
    return g.snapshot()
}

fun main(args: Array<String>) {
    val gart = Gart.of("smear", 1600, 800)
    val g = gart.gartvas()
    val c = g.canvas
    var reach = 40f
    var grain = 7f
    var seed = 1

    fun draw() {
        val flow = flow(seed)
        val fine = flow.smear(d, seed = 1, reach = reach)
        // big specks dont need 1 px steps
        val coarse = flow.smear(d, seed = 2, reach = 3 * reach, grain = grain, step = (grain / 3).coerceIn(1f, 4f))
        val v = MutableVec2()

        c.clear(BwColors.warmPaper)
        c.drawImage(picture { x, y ->
            flow.at(x.toFloat(), y.toFloat(), v)
            val shine = abs(v.toVec2().normalize().cross(light)).pow(5)
            copper.sample((0.2f + 0.6f * shine + 0.5f * (fine[y * d.w + x] - 0.5f)).coerceIn(0f, 1f))
        }, 40f, 40f)
        c.drawImage(picture { x, y -> ink.sample(((coarse[y * d.w + x] - 0.42f) / 0.16f).coerceIn(0f, 1f)) }, 840f, 40f)
        c.drawString("reach ${reach.toInt()}, grain 1", 40f, 786f, font(FontFamily.IBMPlexMono, 18f), fillOf(BwColors.inkBlack))
        c.drawString("reach ${(3 * reach).toInt()}, grain ${grain.toInt()}", 840f, 786f, font(FontFamily.IBMPlexMono, 18f), fillOf(BwColors.inkBlack))
    }

    draw()
    gart.saveImage(g)
    if (detectHeadlessFlags(args)) return

    var image = g.snapshot()
    gart.window().showImage { image }.onKey {
        when (it) {
            Key.KEY_UP -> reach = (reach + 5).coerceAtMost(55f)
            Key.KEY_DOWN -> reach = (reach - 5).coerceAtLeast(5f)
            Key.KEY_RIGHT -> grain = (grain + 2).coerceAtMost(21f)
            Key.KEY_LEFT -> grain = (grain - 2).coerceAtLeast(1f)
            Key.KEY_SPACE -> seed++
            else -> return@onKey
        }
        draw()
        image = g.snapshot()
    }
}
