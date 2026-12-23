#version 150

// The only expensive fracture evaluation. Every proximity ESP pass samples
// this target instead of recalculating noise, cells and veins independently.
in vec2 texCoord0;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform float opacity;
uniform float time;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(vec2 p) {
    vec2 cell = floor(p);
    vec2 local = fract(p);
    local = local * local * (3.0 - 2.0 * local);
    return mix(mix(hash21(cell), hash21(cell + vec2(1.0, 0.0)), local.x),
               mix(hash21(cell + vec2(0.0, 1.0)), hash21(cell + vec2(1.0, 1.0)), local.x), local.y);
}

void main() {
    vec4 source = texture(Sampler0, texCoord0);
    float coverage = smoothstep(0.005, 0.04, max(source.r, max(source.g, source.b)));
    if (coverage <= 0.001) discard;

    vec2 grid = texCoord0 * vec2(86.0, 49.0);
    float shards = hash21(floor(grid));
    float grain = valueNoise(grid * 1.95 + vec2(time * 0.24, -time * 0.17));
    float veins = 0.5 + 0.5 * sin(grid.x * 1.7 - grid.y * 1.25 + grain * 6.0 + time * 1.6);
    float pattern = clamp(shards * 0.68 + grain * 0.24 + veins * 0.08, 0.0, 1.0);
    float threshold = (1.0 - opacity) * 1.30 - 0.20;
    float visible = smoothstep(threshold, threshold + 0.16, pattern);
    float edge = smoothstep(threshold - 0.055, threshold + 0.01, pattern)
            - smoothstep(threshold + 0.01, threshold + 0.075, pattern);
    fragColor = vec4(edge, edge, edge, coverage * visible);
}
