package perspect

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.color.CssColors
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.color.toFillPaint
import dev.oblac.gart.gfx.Point
import dev.oblac.gart.gfx.drawPoly4
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.doubleLoopSequence
import dev.oblac.gart.math.rndb
import dev.oblac.gart.math.rndf
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.perspective.Block3D
import org.jetbrains.skia.Canvas

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("perspective", size, size)
    println(gart)

    val g = gart.gartvas()
    // the city is all in px of a 1024 page, so a bigger page just scales the canvas
    g.canvas.scale(size / 1024f, size / 1024f)
    draw(g.canvas, Dimension(1024, 1024))

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private val size = pi("size", 1024, 256..16384)  // px a side. perspective01-print.sweep makes it big
private val out = ps("out", "perspective")

// 32! 29! 24!
private val pal = Palettes.cool24

// the keeper was made before any seed knob, so these are the nearest seeds out of all of them.
// one seed for everything lands far off, so each kind of number draws from its own

// which vanishing point a block looks at, left then right. one pair a block, front row last
private val VANISH = ps("vanish", "22 22 22  22 12 22  12 11 12")
private val HEIGHTS = pi("heights", 817638540)
private val LEFTS = pi("lefts", 1823519659)   // width of the left faces
private val RIGHTS = pi("rights", 318427818)
private val WINDOWS = pi("windows", 1514489814)

private fun draw(c: Canvas, d: Dimension) {
    c.clear(RetroColors.teal01)
    // fresh on every draw, so a redraw gives the same city
    val hrnd = seededRandom(HEIGHTS)
    val lrnd = seededRandom(LEFTS)
    val rrnd = seededRandom(RIGHTS)
    val wrnd = seededRandom(WINDOWS)
    val vanish = VANISH.split(" ").filter { it.isNotEmpty() }

    val vpLeft1 = Point(-500f, 900f)
    val vpRight1 = Point(1500f, 900f)
    val vpLeft2 = Point(-600f, 1200f)
    val vpRight2 = Point(1400f, 1100f)

    val topPaint = CssColors.transparent.toFillPaint()

    val blocks = doubleLoopSequence(3, 3)
        .mapIndexed { i, (x, y) ->
            var frontBottom = Point(100f + x * 300f + y * 200f, 1200f - x * 200f + y * 200f)
            if (frontBottom.y < d.hf) {
                frontBottom = Point(frontBottom.x, d.hf)    // make sure the bottom point is not on screen
            }
            Block3D.of(
                vpLeft = if (vanish[i][0] == '1') vpLeft1 else vpLeft2,
                vpRight = if (vanish[i][1] == '1') vpRight1 else vpRight2,
                frontBottom = frontBottom,
                height = hrnd.rndf(700f, 900f),
                leftWidth = lrnd.rndf(150f, 250f),
                rightWidth = rrnd.rndf(100f, 200f)
            )
        }
        .sortedBy { it.left.topPoint().y }  // move the highest to the back, drawn first

    blocks.forEachIndexed { index, block ->
        // Draw the faces
        block.left.let { c.drawPoly4(it, pal.safe(index).toFillPaint()) }
        block.right.let { c.drawPoly4(it, pal.safe(index + 3).toFillPaint()) }
        block.horizontalFace()?.let { c.drawPoly4(it, topPaint) }

        if (wrnd.rndb(8, 10)) {
            val window = block.left.shrink(0.3f).move(0f, wrnd.rndf(-50f, -150f))
            c.drawPoly4(window, RetroColors.black01.toFillPaint())
        }
        if (wrnd.rndb(8, 10)) {
            val window = block.right.shrink(0.3f).move(0f, wrnd.rndf(-50f, -150f))
            c.drawPoly4(window, RetroColors.black01.toFillPaint())
        }
    }

//    val block = Block3D.of(
//        vpLeft = vpLeft,
//        vpRight = vpRight,
//        frontBottom = Point(500f, 1200f),
//        height = 800f,
//        leftWidth = 180f,
//        rightWidth = 120f
//    )
//
//    // Draw the faces
//    c.drawPoly4(block.left, leftPaint)
//    c.drawPoly4(block.right, rightPaint)
//    c.drawPoly4(block.horizontalFace(), topPaint)
}
