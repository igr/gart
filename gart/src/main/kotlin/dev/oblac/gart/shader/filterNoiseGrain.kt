package dev.oblac.gart.shader

import dev.oblac.gart.Dimension
import org.jetbrains.skia.ImageFilter

// https://www.shadertoy.com/view/3sGGR
private val sksl = """
uniform float2 resolution;
uniform float intensity;
uniform float cell;
uniform shader image;

half4 main(float2 coord) {
    // Normalized pixel coordinates (from 0 to 1), one for each cell x cell block of px
    float2 uv = (floor(coord / cell) + 0.5) / (resolution.xy / cell);

    float mdf = intensity;  // increase for noise amount 
    float noise = fract(sin(dot(uv, half2(12.9898,78.233)*2.0)) * 43758.5453);

    half4 tex = image.eval(coord);
    half4 col = tex - noise * mdf;
    return col;
}
""".sksl()

/**
 * Creates a noise grain image filter for ALL channels (RGB and Alpha).
 * This affects transparency and blends with background when used with Paint's imageFilter.
 *
 * [cell] is the side of one grain in px. At 1 every px gets its own grain. A piece drawn at a
 * print size passes its scale (size over the default size): the print then has the grain of the
 * default render, only bigger.
 */
fun createNoiseGrainFilter(intensity: Float, d: Dimension, cell: Float = 1f): ImageFilter {
    sksl.uniform("intensity", intensity)
    sksl.uniform("resolution", d.wf, d.hf)
    sksl.uniform("cell", cell)
    return ImageFilter.makeRuntimeShader(
        sksl,
        shaderName = "image",
        input = null
    )
}
