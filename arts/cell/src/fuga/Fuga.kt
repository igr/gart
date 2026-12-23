package fuga

import dev.oblac.gart.Gart
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.gfx.drawCircle
import dev.oblac.gart.gfx.fillOf
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pf
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.seededRandom
import dev.oblac.gart.util.Stopwatch
import org.jetbrains.skia.Point

/*
 * fuga - three kinds of beads on a board. each kind eats the next one round the circle, like
 * rock, paper, scissors. an eaten bead leaves a hole, and a neighbour fills the hole with its
 * own kind. no kind can win: the one that grows feeds the one that eats it. so they chase each
 * other round in arms that never stop. I stop the board at one moment.
 *
 * run: ./gradlew :arts:cell:classes :arts:cell:writeClasspath -q
 *      java @arts/cell/build/classpath.txt -Dheadless=1 fuga.FugaKt
 */
private const val W = 1024
private const val H = 1024
private val SEED = pi("seed", 1)
private val OUT = ps("out", "fuga")
private val SS = pi("ss", 2, 1..4)

private val BOARD = pi("board", 200, 20..600) // beads a side
private val MOVE = pf("move", 5f, 0f..40f) // how often two neighbours swap places, against eating. more makes the arms wider
private val TIME = pi("time", 300, 1..5000) // how long they chase. in one turn a bead gets about one try to eat

private const val KINDS = 3
private const val MARGIN = 62f
private const val BEAD = 0.86f // a bead against its square

private val PAL = Palettes.cool1
private val GROUND = PAL.darkest()
private val INKS = PAL.pick(2, 4, 7)

fun main(args: Array<String>) {
    val gart = Gart.of("fuga", W, H)
    val sw = Stopwatch()
    val rnd = seededRandom(SEED)

    // 0 is a hole, 1..3 the kinds
    val board = IntArray(BOARD * BOARD) { 1 + rnd.nextInt(KINDS) }
    val odds = 2f + MOVE
    val tries = (TIME.toLong() * BOARD * BOARD * odds.toDouble()).toLong()
    var n = 0L
    while (n < tries) {
        n++
        val x = rnd.nextInt(BOARD)
        val y = rnd.nextInt(BOARD)
        // one of its four neighbours. the board is a ring both ways, no edge to hide at
        val side = rnd.nextInt(4)
        val nx = (x + (if (side == 0) 1 else if (side == 1) -1 else 0) + BOARD) % BOARD
        val ny = (y + (if (side == 2) 1 else if (side == 3) -1 else 0) + BOARD) % BOARD
        val i = y * BOARD + x
        val j = ny * BOARD + nx
        val a = board[i]
        val b = board[j]
        val roll = rnd.nextFloat() * odds
        if (roll < 1f) {
            if (a != 0 && b == a % KINDS + 1) board[j] = 0 // a eats b
        } else if (roll < 2f) {
            if (a != 0 && b == 0) board[j] = a // a fills the hole
        } else {
            board[i] = b
            board[j] = a
        }
    }

    val big = gart.supersampled(SS)
    val c = big.canvas
    c.clear(GROUND)
    c.scale(SS.toFloat(), SS.toFloat())
    val pitch = (W - 2 * MARGIN) / BOARD
    val inks = INKS.map { fillOf(it) }
    for (y in 0 until BOARD) for (x in 0 until BOARD) {
        val kind = board[y * BOARD + x]
        if (kind == 0) continue
        c.drawCircle(Point(MARGIN + (x + 0.5f) * pitch, MARGIN + (y + 0.5f) * pitch), pitch * BEAD / 2, inks[kind - 1])
    }

    val g = big.downsample(SS)
    gart.saveImage(g, OUT.ensureExtension())
    println("fuga: seed=$SEED, $BOARD x $BOARD beads, ${sw.ms}ms")
    if (!detectHeadlessFlags(args)) gart.window().showImage(g)
}
