#version 330 core
#extension GL_ARB_separate_shader_objects : require

#include <silentrot:stable_noise.glsl>

layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 finalColor;

uniform sampler2D MaskSampler;

layout(std140) uniform ChamsStyle {
    vec4 ChamsColor;
    vec4 ChamsParams;
};

float hash21(vec2 value) {
    return silentrotHash(value);
}

float noise(vec2 value) {
    vec2 cell = floor(value);
    vec2 local = fract(value);
    local = local * local * (3.0 - 2.0 * local);
    return mix(
        mix(hash21(cell), hash21(cell + vec2(1.0, 0.0)), local.x),
        mix(hash21(cell + vec2(0.0, 1.0)), hash21(cell + vec2(1.0)), local.x),
        local.y
    );
}

// Holographic projection: horizontal glitch slices, rolling scanlines, a bright rim where the
// silhouette meets the background and a slow flicker, all in the chosen colour.
void main() {
    float time = ChamsParams.x;
    vec2 texel = 1.0 / vec2(textureSize(MaskSampler, 0));

    // Occasional horizontal tearing: whole bands of rows shift sideways for a few frames.
    float band = floor(uv.y * 48.0);
    float tear = hash21(vec2(band, floor(time * 6.0)));
    float tearAmount = step(0.93, tear) * (hash21(vec2(band, 3.7 + floor(time * 6.0))) - 0.5) * 0.02;
    vec2 sampleUv = uv + vec2(tearAmount, 0.0);

    float mask = texture(MaskSampler, sampleUv).a;
    if (mask < 0.01) {
        discard;
    }

    // Rim: how much of the silhouette is missing around this pixel.
    float rim = 0.0;
    float radius = 2.0;
    rim += 1.0 - texture(MaskSampler, sampleUv + vec2(texel.x, 0.0) * radius).a;
    rim += 1.0 - texture(MaskSampler, sampleUv - vec2(texel.x, 0.0) * radius).a;
    rim += 1.0 - texture(MaskSampler, sampleUv + vec2(0.0, texel.y) * radius).a;
    rim += 1.0 - texture(MaskSampler, sampleUv - vec2(0.0, texel.y) * radius).a;
    rim += (1.0 - texture(MaskSampler, sampleUv + texel * radius).a) * 0.7;
    rim += (1.0 - texture(MaskSampler, sampleUv - texel * radius).a) * 0.7;
    rim += (1.0 - texture(MaskSampler, sampleUv + vec2(texel.x, -texel.y) * radius).a) * 0.7;
    rim += (1.0 - texture(MaskSampler, sampleUv + vec2(-texel.x, texel.y) * radius).a) * 0.7;
    rim = clamp(rim / 3.2, 0.0, 1.0);
    rim = pow(rim, 0.7);

    // Fine static scanlines plus one bright bar rolling upwards.
    float lines = 0.55 + 0.45 * sin(uv.y * 900.0 + time * 4.0);
    float sweep = fract(uv.y * 0.9 - time * 0.35);
    float bar = smoothstep(0.0, 0.03, sweep) * (1.0 - smoothstep(0.03, 0.10, sweep));
    // Drifting interference blotches so the fill is not flat.
    float interference = noise(vec2(uv.x * 4.0, uv.y * 14.0 - time * 1.2));
    float flicker = 0.88 + 0.12 * sin(time * 23.0) * sin(time * 7.3 + 1.0);

    vec3 base = ChamsColor.rgb;
    vec3 bright = min(base * 1.6 + 0.35, vec3(1.0));
    vec3 color = base * (0.7 + 0.4 * interference) * (0.75 + 0.25 * lines);
    color += bright * bar * 0.9;
    color += bright * rim * 1.4;
    // Slight chromatic split on the rim for a projector feel.
    color.r += rim * 0.15 * step(0.0, tearAmount);
    color.b += rim * 0.15 * step(tearAmount, 0.0);
    color *= flicker;

    // The body stays see-through; the rim, the sweep bar and the scanlines carry the opacity.
    float alpha = mask * ChamsColor.a * (0.22 + 0.16 * lines + 0.95 * rim + 0.5 * bar);
    finalColor = vec4(clamp(color, 0.0, 1.0), clamp(alpha, 0.0, 1.0));
}
