package dev.oblac.gart.shader

import dev.oblac.gart.Dimension
import org.jetbrains.skia.ImageFilter

private val sksl = """
uniform float2 resolution;
uniform shader image;
uniform float intensity;
uniform float grain;

float random(vec2 p) {
    vec2 K1 = vec2(
        23.14069263277926, // e^pi (Gelfond's constant)
        2.665144142690225  // 2^sqrt(2) (Gelfond–Schneider constant)
    );
    return fract( cos( dot(p,K1) ) * 43758.5453 );
}

vec4 main(vec2 fragCoord)  {
    // Normalized pixel coordinates (from 0 to 1)
    vec2 uv = (floor(fragCoord/grain) + 0.5)/(resolution.xy/grain);
        
    vec2 uvRandom = uv;
    float amount = 0.2;
    uvRandom.y *= random(vec2(uvRandom.y,amount));
    vec4 tex = vec4(image.eval(fragCoord));
    tex.rgb += random(uvRandom)*intensity;

    return vec4(tex);
}
""".sksl()

/**
 * Creates a noise grain image filter for RGB channels only.
 *
 * A grain is [grain] px a side. The noise depends only on which grain it is, so a page drawn [grain]
 * times bigger gets the same grains, only bigger. For that, [d] is the big page. Do not scale the
 * canvas when the layer is saved: Skia then runs the filter at the small size and blows it up.
 */
fun createNoiseGrain2Filter(intensity: Float, d: Dimension, grain: Float = 1f): ImageFilter {
    sksl.uniform("intensity", intensity)
    sksl.uniform("grain", grain)
    sksl.uniform("resolution", d.wf, d.hf)
    return ImageFilter.makeRuntimeShader(
        sksl,
        shaderName = "image",
        input = null
    )
}
