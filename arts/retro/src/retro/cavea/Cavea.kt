package retro.cavea

import dev.oblac.gart.Gart
import dev.oblac.gart.angle.Degrees
import dev.oblac.gart.angle.Radians
import dev.oblac.gart.color.Palette
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.tri3d.CameraPose
import dev.oblac.gart.tri3d.Lens
import dev.oblac.gart.tri3d.Mesh
import dev.oblac.gart.tri3d.Scene
import dev.oblac.gart.tri3d.box
import dev.oblac.gart.vector.Vec3
import kotlin.math.atan

/**
 * cavea - a cage of square beams, seen from inside. the page holds more than half of the sky
 * round the eye. the lens keeps every angle, so each straight beam is an arc of a circle. a face
 * takes the ink of the way it looks: red, black or paper. past the cage there is only paper, so
 * a face that looks up and the air are the same thing.
 */
private val beam = pf("beam", 0.24f, 0.04f..0.45f) // how thick a beam is, a cell is 1
private val reach = pi("reach", 2, 1..12)         // cells from the middle out to the wall. 1 is an emblem, 3 is a deep hall
private val lens = pf("lens", 1.4f, 0.2f..6f)     // how much sky. at 1 the middle of each side is 90 degrees off ahead
private val yaw = Degrees(pf("yaw", 215f))        // where the eye looks, round
private val pitch = Degrees(pf("pitch", -30f))    // and up. 215 and -30 look back into the cage, not out of it
private val size = pi("size", 1024, 256..16384)  // px a side. cavea-print.sweep makes it big
private val out = ps("out", "cavea")

private const val FRAME = 40f / 1024f // paper round the square, page widths
private const val SS = 4              // the cage is all hard edges, so a pixel is the mean of 4x4 rays

private val inks = Palette.of(
    RetroColors.red01,
    RetroColors.black01,
    RetroColors.white01
)

private const val PAPER = 2

private val sides = inks.pick(0, 0, 1, 1, PAPER, PAPER)

private val EYE = Vec3(0.6f, -0.38f, 0.42f)

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("cavea", size, size)
    println(gart)
    val g = gart.gartvas()
    val c = g.canvas
    val d = gart.d

    c.clear(inks[PAPER])

    // stereographic: ahead is the middle, and every circle in the sky stays a circle on the page.
    // a straight line is a circle in the sky. the knob is the tan of a quarter of what the lens sees
    val glass = Lens.stereographic(Radians(4f * atan(lens)))
    val eye = CameraPose(EYE, yaw.radians, -pitch.radians) // the engine pitches down, the knob up

    val frame = (FRAME * d.w).toInt()
    val side = d.w - 2 * frame
    val view = Scene.renderLens(glass, eye, cage(), side, side, inks[PAPER], ss = gart.fitSupersample(SS))
    c.drawImage(view.snapshot(), frame.toFloat(), frame.toFloat())

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun cage(): Mesh {
    val h = beam / 2f
    val wall = reach + h
    val beams = ArrayList<Mesh>()
    for (i in -reach..reach) for (j in -reach..reach) {
        beams += box(Vec3(-wall, i - h, j - h), Vec3(wall, i + h, j + h), sides)
        beams += box(Vec3(i - h, -wall, j - h), Vec3(i + h, wall, j + h), sides)
        beams += box(Vec3(i - h, j - h, -wall), Vec3(i + h, j + h, wall), sides)
    }
    return Mesh(beams.flatMap { it.faces })
}
