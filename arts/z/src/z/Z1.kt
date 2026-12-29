package z

import dev.oblac.gart.Gart
import dev.oblac.gart.Gartmap
import dev.oblac.gart.color.Palettes
import dev.oblac.gart.fx.downsample
import dev.oblac.gart.fx.fitSupersample
import dev.oblac.gart.fx.supersampled
import dev.oblac.gart.io.detectHeadlessFlags
import dev.oblac.gart.io.ensureExtension
import dev.oblac.gart.io.pi
import dev.oblac.gart.io.ps
import dev.oblac.gart.math.Complex.Companion.imag
import dev.oblac.gart.math.Complex.Companion.real
import dev.oblac.gart.math.arcsinh
import dev.oblac.gart.math.map
import kotlin.math.floor

private val size = pi("size", 1024, 256..16384) // px a side. z1-print.sweep makes it big
private val ss = pi("ss", 3, 1..4)
private val out = ps("out", "z1")

fun main(args: Array<String>) {
    val headless = detectHeadlessFlags(args)
    val gart = Gart.of("z1", size, size)
    println(gart)

    // every px gets its colour straight. it was drawPoint on the px corners: each px got a quarter
    // of four points over black, a third of the black showed through and it all went dull
    val ss = gart.fitSupersample(ss)
    val big = gart.supersampled(ss)
    draw(Gartmap(big))
    val g = big.downsample(ss)

    gart.saveImage(g, out.ensureExtension("png"))
    if (!headless) gart.window().showImage(g)
}

private val p = Palettes.colormap092.expand(256)

private fun draw(px: Gartmap) {
    val d = px.d
    for (j in 0 until d.h) {
        val y = map(j + .5f, 0, d.h, -1, 1)
        for (i in 0 until d.w) {
            val x = map(i + .5f, 0, d.w, -1, 1)

            // formula
            val z = real(floor(4 * (x + y)).toDouble()) + arcsinh(imag(8.0 * (x - y)))

            // draw this
            val r = z.real

            val normalized = ((r + 10.0) / 14.0).coerceIn(0.0, 1.0)

            px[i, j] = p[(normalized * 255).toInt()]
        }
    }
    px.drawToCanvas()
}
