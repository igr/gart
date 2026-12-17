package orbita

import dev.oblac.gart.Gart
import dev.oblac.gart.color.BwColors
import dev.oblac.gart.color.Palette
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.offset
import dev.oblac.gart.gfx.strokeOf
import dev.oblac.gart.gfx.vecTo
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.TAUf
import dev.oblac.gart.vector.Vec2
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.Point
import org.jetbrains.skia.Rect
import java.security.MessageDigest
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/*
 * orbita - one line, walked out of the digits of pi.
 *
 * each digit is a heading on a compass with ten points, 36 degrees apart. the pen goes one
 * unit that way, then reads the next digit. the digits are not in order round the compass:
 * its 0 3 1 4 6 2 5 8 9 7, clockwise from twelve oclock.
 *
 * with this compass, step 1031 is the first to cross step 1. thats where the walk stops.
 * i count crossings between straight steps, before rounding the corners. touches dont count.
 * i checked all 362,880 compasses with 0 fixed at twelve oclock. exactly 30 first cross
 * step 1 on step 1031. they form 15 mirror pairs.
 *
 * i did not pick 1031, the walk did. it is a fine number to stop on:
 * - it is prime, and it is prime number 173. 173 is prime too, so 1031 is a prime with a prime index.
 *   the chain stops there: 173 is prime number 40.
 * - 1033 is prime, so they are twins. 2 * 1031 + 1 = 2063 is prime as well (a sophie germain prime).
 * - read it backwards, 1301, and it is another prime.
 * - 1031 ones in a row is a prime. only five such counts are proven: 2, 19, 23, 317 and 1031.
 * - it is 3 more than a multiple of 4, so no two squares add up to it.
 *
 * the walk is all corners, but the pen is not. each step is one soft curve that goes through
 * its two corners. when a step goes straight back the way it came, the pair opens into a leaf.
 * `curl` sets how round the corners are and `leaf` how wide a leaf opens.
 *
 * the colour follows the step number, not the digit, so it shows the order of the walk.
 * there are two editions, paper and midnight. each has its own ground and ten inks.
 *
 *   java @"$(git rev-parse --show-toplevel)/arts/unmath/build/classpath.txt" -Dheadless=1 -Dedition=midnight orbita.OrbitaKt
 */

private val SIDE = pi("size", 1200, 64..12000)
private val SS = pi("ss", 2, 1..4)
private val EDITION = Edition.valueOf(ps("edition", "paper").uppercase())
private val OUT = ps("out", "orbita")
private val CURL = pf("curl", 0.5f, 0f..1.5f) // how round a corner is
private val LEAF = pf("leaf", 3f, 0f..8f)

private const val FILL = 0.818f
private const val NIB = 0.00375f

private enum class Edition(val ground: Int, val ink: Palette) {
    PAPER(
        BwColors.ivoryPaper,
        Palette(0xFF112752, 0xFF1646A6, 0xFF0B69AC, 0xFF008F98, 0xFF18A28B, 0xFFDCA537, 0xFFFB7931, 0xFFF44628, 0xFFCE1D41, 0xFF860F45)
    ),
    MIDNIGHT(
        BwColors.midnightBlue,
        Palette(0xFF478CFF, 0xFF269DF4, 0xFF28C5DA, 0xFF60DABB, 0xFFB5DAA6, 0xFFFFC56A, 0xFFFF904A, 0xFFFF5C39, 0xFFFE4250, 0xFFFF4986)
    ),
}

// the walk

private const val STEPS = 1031
internal const val COMPASS = "0314625897" // clockwise from twelve oclock

private const val PI_DIGITS = """
    3141592653589793238462643383279502884197169399375105820974944592307816406286208998628034825342117067
    9821480865132823066470938446095505822317253594081284811174502841027019385211055596446229489549303819
    6442881097566593344612847564823378678316527120190914564856692346034861045432664821339360726024914127
    3724587006606315588174881520920962829254091715364367892590360011330530548820466521384146951941511609
    4330572703657595919530921861173819326117931051185480744623799627495673518857527248912279381830119491
    2983367336244065664308602139494639522473719070217986094370277053921717629317675238467481846766940513
    2000568127145263560827785771342757789609173637178721468440901224953430146549585371050792279689258923
    5420199561121290219608640344181598136297747713099605187072113499999983729780499510597317328160963185
    9502445945534690830264252230825334468503526193118817101000313783875288658753320838142061717766914730
    3598253490428755468731159562863882353787593751957781857780532171226806613001927876611195909216420198
    9380952572010654858632788659361
"""

internal fun piDigits(): String {
    val digits = PI_DIGITS.filterNot { it.isWhitespace() }
    require(digits.length == STEPS && digits.all { it in '0'..'9' })
    // one wrong digit and the whole line goes somewhere else
    val sha = MessageDigest.getInstance("SHA-256").digest(digits.toByteArray()).joinToString("") { "%02x".format(it) }
    check(sha == "70ba1c7087276613d7f1333d526d52b3d098b27ab4190707ae8e2137c1e45882") { "wrong digits" }
    return digits
}

private fun orbit(digits: String): List<Point> {
    val step = List(10) { d ->
        val a = COMPASS.indexOf(d.digitToChar()) * TAUf / 10
        Vec2(sin(a), -cos(a))
    }
    return digits.runningFold(Point(0f, 0f)) { p, ch -> p.offset(step[ch.digitToInt()]) }
}

// the colour goes with the step number
private fun stepColor(i: Int, ink: Palette): Int {
    val j = (i * 3499 + 515) / (STEPS - 1)
    val k = minOf(9 * j / 3499, 8)
    val r = 9 * j - 3499 * k
    fun channel(shift: Int): Int {
        val a = (ink[k] ushr shift) and 255
        val b = (ink[k + 1] ushr shift) and 255
        return ((3499 - r) * a + r * b + 1749) / 3499
    }
    return (255 shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

// which way the pen is going as it passes each corner
private fun headings(p: List<Point>, curl: Float, leaf: Float) = List(p.size) { i ->
    when (i) {
        0 -> p[0].vecTo(p[1]) * (2 * curl)
        p.lastIndex -> p[i - 1].vecTo(p[i]) * (2 * curl)
        else -> {
            val through = p[i - 1].vecTo(p[i + 1])
            if (through.length() > .001f) through * curl // the shortest real way through is 0.62
            else p[i - 1].vecTo(p[i]).perpendicular() * (leaf * curl * if (i % 2 == 0) 1 else -1)
        }
    }
}

// one step as a cubic: the corner, two handles, the next corner
private class Stroke(val a: Point, val b: Point, val c: Point, val d: Point) {
    fun path() = PathBuilder().moveTo(a).cubicTo(b, c, d).detach()
}

private fun strokes(p: List<Point>, curl: Float, leaf: Float): List<Stroke> {
    val h = headings(p, curl, leaf)
    return List(p.size - 1) { i -> Stroke(p[i], p[i].offset(h[i] / 3), p[i + 1].offset(h[i + 1] / -3), p[i + 1]) }
}

// the pen //////

// fit on the corners, not on the curves: the sheet must not move when curl does
private fun draw(c: Canvas, p: List<Point>, curves: List<Stroke>, side: Float) {
    val box = Rect(p.minOf { it.x }, p.minOf { it.y }, p.maxOf { it.x }, p.maxOf { it.y })
    val scale = FILL * side / max(box.width, box.height)

    c.clear(EDITION.ground)
    c.save()
    c.translate(side / 2, side / 2)
    c.scale(scale, scale)
    c.translate(-(box.left + box.right) / 2, -(box.top + box.bottom) / 2)
    // one by one and in order, so a late step lies over an early one
    curves.forEachIndexed { i, s ->
        c.drawPath(s.path(), strokeOf(stepColor(i, EDITION.ink), NIB * side / scale).apply { strokeCap = PaintStrokeCap.ROUND })
    }
    c.restore()
}

fun main(args: Array<String>) {
    val gart = Gart.of("orbita", SIDE, SIDE)
    val walk = orbit(piDigits())
    val curves = strokes(walk, CURL, LEAF)
    println("orbita: ${walk.size - 1} steps")

    val big = gart.supersampled(SS)
    draw(big.canvas, walk, curves, (SIDE * SS).toFloat())
    val g = big.downsample(SS)
    gart.saveImage(g, OUT.ensureExtension())
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
