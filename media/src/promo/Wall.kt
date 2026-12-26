package promo

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gartmap
import dev.oblac.gart.Gartvas
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.blue
import dev.oblac.gart.color.colorScale
import dev.oblac.gart.color.gradientOf
import dev.oblac.gart.color.green
import dev.oblac.gart.color.red
import dev.oblac.gart.color.space.ColorLAB
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.gfx.alpha
import dev.oblac.gart.gfx.blendMode
import dev.oblac.gart.gfx.center
import dev.oblac.gart.gfx.contains
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.gfx.ofCenter
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.gfx.paint
import dev.oblac.gart.gfx.shrink
import dev.oblac.gart.gfx.splitToGrid
import dev.oblac.gart.util.loadResourceAsBytes
import dev.oblac.gart.vector.Vec2
import dev.oblac.gart.vector.Vec3
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val SS = 3

private const val OVER = 6f    // inches between the furniture and the print, thats how people hang them
private const val AIR = 1f     // inches, the least there is round the print, to a thing or to the edge
private const val SILL = 5f    // inches of furniture that always show, or the print hangs over nothing
private const val SAME = 8f    // in lab. khaki on the apricot wall is 9 off and holds, on the sand its 6 and gone

// a sheet of paper, not a panel: a thin line right under it and two soft ones you nearly dont see.
// in inches. the window is on the left in all the rooms, so they all fall to the right
private class Shade(val off: Vec2, val soft: Float, val dark: Float)

private val shades = listOf(
    Shade(Vec2(0.33f, 0.47f), 0.72f, 0.14f),
    Shade(Vec2(0.15f, 0.22f), 0.25f, 0.26f),
    Shade(Vec2(0.04f, 0.07f), 0.055f, 0.42f),
)

/** What we see of the wall and where the print hangs on it, both in pixels of the room picture. */
class Spot(val frame: Rect, val print: Rect)

/** The finished photo. [lost] is how much of the edge of the print you cant tell from the wall, 0 to 1. */
class Hung(val photo: Gartvas, val lost: Float)

/** The picture of a [room], ready to hang a print on. */
class Wall(private val room: Room) {
    private val empty = Image.makeFromEncoded(loadResourceAsBytes("/promo/${room.name}.png") ?: error("no picture of ${room.name} in media/res/promo"))
    private val d = Dimension(empty.width, empty.height)
    private val pixels = Gartmap(Gartvas(d).also { it.canvas.drawImage(empty, 0f, 0f) })

    /** The [art] on the wall, [size] inches on its long side, framed for this [format]. */
    fun hang(art: Image, size: Float, format: Format): Hung {
        val spot = spot(art, size, format)
        val print = spot.print
        val big = Gartvas(Dimension(format.d.w * SS, format.d.h * SS))
        val k = big.d.wf / spot.frame.width
        val c = big.canvas
        c.scale(k, k)
        c.translate(-spot.frame.left, -spot.frame.top)
        c.drawImageRect(empty, d.rect, d.rect, SamplingMode.MITCHELL, null, true)

        shades.forEach {
            c.drawRect(print.offset(it.off.x * INCH, it.off.y * INCH), fillOf(BwColors.inkBlack).alpha((255 * it.dark).toInt()).apply {
                maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, it.soft * INCH)
            })
        }

        val sampling = if (art.width > print.width * k) FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR) else SamplingMode.MITCHELL
        c.drawImageRect(art, Rect.makeWH(art.width.toFloat(), art.height.toFloat()), print, sampling, null, true)
        c.drawRect(print, fillOf(BwColors.charcoalGray).blendMode(BlendMode.SCREEN))  // matt paper, its black is never black
        c.drawRect(print, paint().blendMode(BlendMode.MULTIPLY).apply { shader = light(print) })
        val photo = big.downsample(SS)
        return Hung(photo, lost(Gartmap(photo), spot))
    }

    // the whole width of the wall always, so a format is only more or less of it up and down
    private fun spot(art: Image, size: Float, format: Format): Spot {
        val h = d.wf * format.d.hf / format.d.wf
        val k = size * INCH / max(art.width, art.height)
        val half = Vec2(art.width * k / 2, art.height * k / 2)
        val air = AIR * INCH
        val inTheWay = room.things.filter { it.left < d.cx + half.x + air && it.right > d.cx - half.x - air }
        val y = min(LINE - OVER * INCH, inTheWay.minOfOrNull { it.top - air } ?: LINE) - half.y

        val top = (y - format.eye * h).coerceIn(max(0f, LINE + SILL * INCH - h), d.hf - h)
        val frame = Rect.makeXYWH(0f, top, d.wf, h)
        val print = Rect.ofCenter(Point(d.cx, y), half.x * 2, half.y * 2)
        require(frame.shrink(air).contains(print)) { "$size inch doesnt fit in ${room.name}, not in the ${format.name.lowercase()}" }
        return Spot(frame, print)
    }

    // the light falls off over the wall and the paper has to do the same. only the slope of it, from the
    // four quarters behind the print: the plaster has clouds and paper has none.
    // the pale walls give 0.87 to 0.95. the black one gives 0.64, and that ate the colors of the work
    private fun light(at: Rect): Shader {
        val (tl, tr, bl, br) = at.splitToGrid(2, 2).map { lumIn(it) }
        val mean = (tl + tr + bl + br) / 4
        val slope = Vec2((tr + br - tl - bl) / at.width, (bl + br - tl - tr) / at.height)
        val far = (abs(slope.x) * at.width + abs(slope.y) * at.height) / 2  // what the brightest corner has over the middle
        val to = slope * (far / (slope.dot(slope) + 1e-9f))
        val dim = max(0.9f, (mean - far) / (mean + far))
        val middle = at.center()
        return Shader.makeLinearGradient(
            middle.offset(-to.x, -to.y), middle.offset(to.x, to.y),
            gradientOf(intArrayOf(colorScale(room.white, dim), room.white)),
        )
    }

    // a walk round the print, half an inch of paper against half an inch of wall. the shadow doesnt count
    private fun lost(photo: Gartmap, spot: Spot): Float {
        val k = photo.wf / spot.frame.width
        val half = Vec2(spot.print.width / 2, spot.print.height / 2)
        val bit = INCH / 2
        var gone = 0
        listOf(Vec2(0f, -1f), Vec2(1f, 0f), Vec2(0f, 1f), Vec2(-1f, 0f)).forEach { out ->
            repeat(20) {
                val along = out.perpendicular() * ((it + 0.5f) / 10 - 1)
                val at = spot.print.center().offset((out + along) * half)
                val wall = Rect.ofCenter(at.offset(out * (bit / 2)), bit, bit)
                val paper = Rect.ofCenter(at.offset(out * (-bit / 2)), bit, bit)
                    .offset(-spot.frame.left, -spot.frame.top).scale(k)
                if ((labIn(photo, paper) - labIn(pixels, wall)).length() < SAME) gone++
            }
        }
        return gone / 80f
    }

    private fun lumIn(r: Rect) = meanIn(pixels, r).dot(Vec3(0.299f, 0.587f, 0.114f)) * 255

    private fun labIn(map: Gartmap, r: Rect) = meanIn(map, r).let { ColorLAB.of(Color4f(it.x, it.y, it.z)) }.let { Vec3(it.l, it.a, it.b) }

    private fun meanIn(map: Gartmap, r: Rect): Vec3 {
        var red = 0.0
        var green = 0.0
        var blue = 0.0
        var n = 0
        for (y in r.top.toInt() until r.bottom.toInt()) {
            for (x in r.left.toInt() until r.right.toInt()) {
                val c = map[x, y]
                red += red(c)
                green += green(c)
                blue += blue(c)
                n++
            }
        }
        return Vec3((red / n / 255).toFloat(), (green / n / 255).toFloat(), (blue / n / 255).toFloat())
    }
}
