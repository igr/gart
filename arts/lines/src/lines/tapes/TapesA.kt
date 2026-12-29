package lines.tapes

import dev.oblac.gart.Dimension
import dev.oblac.gart.Gart
import dev.oblac.gart.angle.Radians
import dev.oblac.gart.color.RetroColors
import dev.oblac.gart.gfx.*
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.pl
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.seededRandom
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PathEffect
import kotlin.math.sin
import kotlin.random.Random

private val size = pi("size", 1024, 256..16384)  // px a side. tapesA-print.sweep makes it big
private val layout = pl("layout", 1758624834588L) // where the tapes lie. its a time in ms, the old hero took the clock for a seed
private val seed = pi("seed", 9) // the grain in the tapes
private val out = ps("out", "tapesA")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("tapesA", size, size)
    println(gart)

    val g = gart.gartvas()
    g.canvas.scale(size / 1024f, size / 1024f)
    draw(g.canvas, Dimension(1024, 1024))

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private fun draw(c: Canvas, d: Dimension) {
    c.clear(RetroColors.black01)
    c.drawCircle(512f, 512f, 300f, fillOf(RetroColors.white01))

    val rnd = seededRandom(seed)
    generateOverlappingClosedPath(7, radius = 500f, centerX = 512f, centerY = 512f, randomSeed = layout)
        .let { lines ->
            linesToRects(lines, tapeWidth = 60f)
    }.forEach {
        c.save()
        c.clipPath(it.path)
        drawGrungePoly4v2(c, it, RetroColors.red01, rnd)
        drawGrungePoly4v3(c, it, RetroColors.red01, rnd)
        c.restore()
    }


}

private fun linesToRects(lines: List<Line>, tapeWidth: Float): List<Poly4> {
    if (lines.size < 2) return emptyList()

    val perpLines = mutableListOf<Line>()

    // Iterate through all pairs of consecutive lines
    for (i in 0 until lines.size) {
        val line1 = lines[i]
        val line2 = lines[(i + 1) % lines.size] // Wrap around for closed path

        // Find line between two lines
        val dLineBetween = lineBetweenTwoLines(line1, line2)

        // Rotate DLine for 90 degrees (get perpendicular)
        val rotatedDLine = dLineBetween.perpendicularDLine()

        // Create line from DLine at point line1.b with tapeWidth
        val pline1 = rotatedDLine.toLine(line1.b, tapeWidth)
        val pline2 = rotatedDLine.toLine(line1.b, -tapeWidth)
        perpLines.add(Line(pline1.b, pline2.b))
    }

    // Now construct rectangles from all such new lines by connecting pairs
    val rectangles = mutableListOf<Poly4>()
    for (i in 0 until perpLines.size) {
        val currentLine = perpLines[i]
        val nextLine = perpLines[(i + 1) % perpLines.size] // Wrap around

        // Create rectangle from the four corner points
        var rect = Poly4(currentLine.a, currentLine.b, nextLine.a, nextLine.b)
        if (intersectionOf(Line(rect.b, rect.c), Line(rect.d, rect.a)) != null) {
            rect = Poly4(currentLine.a, currentLine.b, nextLine.b, nextLine.a)
        }
        rectangles.add(rect)
    }

    return rectangles
}

private fun lineBetweenTwoLines(line1: Line, line2: Line): DLine {
    val angle = line1.angleTo(line2) / 2f + line1.angle()
    return DLine.of(line1.b, angle + Radians.PI_HALF)
}

private fun drawGrungePoly4v2(c: Canvas, poly: Poly4, color: Int, rnd: Random) {
    val points = poly.path.toPoints(1000)
    repeat(2000) {
        val p1 = points.random(rnd)
        val p2 = points.random(rnd)
        c.drawLine(
            p1.x, p1.y, p2.x, p2.y,
            strokeOf(color, 0.3f).apply {
                this.alpha = 40
                this.pathEffect = PathEffect.makeDiscrete(10f, 30f, rnd.nextInt())
            }
        )
    }
    c.drawPoly4(poly, strokeOf(color, 0.3f))
}

private fun drawGrungePoly4v3(c: Canvas, poly: Poly4, color: Int, rnd: Random) {
    val lines = poly.lines().sortedBy { it.length() }
    val sideOne = lines[2]
    val sideTwo = lines[3]

    val sideOnePoints = sideOne.points(200)
    val sideTwoPoints = sideTwo.points(200).reversed()

    sideOnePoints.zip(sideTwoPoints)
        .map { (a, b) -> Line(a, b) }
        .filterIndexed { i, _ ->
            val sin = sin(i / 10f)
            rnd.nextDouble() < (sin + 1) / 2
        }
        .forEach {
            repeat(10) { r ->
                c.drawLine(
                    it.a.x, it.a.y, it.b.x, it.b.y,
                    strokeOf(color, 4.8f).apply {
                        this.alpha = 10
                        this.pathEffect = PathEffect.makeDiscrete(8f, 8f, rnd.nextInt())
                    }
                )
            }
        }

}
