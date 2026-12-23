#version 330

#define TAU 6.2832

layout(std140) uniform Globals {
    ivec3 CameraBlockPos;
    vec3 CameraOffset;
    vec2 ScreenSize;
    float GlintAlpha;
    float GameTime;
    int MenuBlurRadius;
    int UseRgss;
};

in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

mat2 Rotate(float angle) {
    return mat2(cos(angle), sin(angle), -sin(angle), cos(angle));
}

float CircleSDF(vec2 p, float r) {
    return length(p) - r;
}

float LineSDF(vec2 p, vec2 a, vec2 b, float s) {
    vec2 pa = a - p;
    vec2 ba = a - b;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h) - s;
}

float RandomFloat(vec2 seed) {
    seed = sin(seed * vec2(123.45, 546.23)) * 345.21 + 12.57;
    return fract(seed.x * seed.y);
}

float SimpleNoise(vec2 uv, float octaves) {
    float sn = 0.0;
    float amplitude = 1.0;
    float deno = 0.0;
    octaves = clamp(octaves, 1.0, 6.0);
    for (float i = 1.0; i <= 6.0; i++) {
        if (i > octaves) break;
        vec2 grid = smoothstep(0.0, 1.0, fract(uv));
        vec2 id = floor(uv);
        vec2 offs = vec2(0.0, 1.0);
        float bl = RandomFloat(id);
        float br = RandomFloat(id + offs.yx);
        float tl = RandomFloat(id + offs);
        float tr = RandomFloat(id + offs.yy);
        sn += mix(mix(bl, br, grid.x), mix(tl, tr, grid.x), grid.y) * amplitude;
        deno += amplitude;
        uv *= 3.5;
        amplitude *= 0.5;
    }
    return sn / deno;
}

vec3 Bolt(vec2 uv, float len, float ind, float time, vec3 tint) {
    vec2 t = vec2(0.0, mod(time, 200.0) * 2.0);

    float sn = SimpleNoise(uv * 20.0 - t * 3.0 + vec2(ind * 1.5, 0.0), 2.0) * 2.0 - 1.0;
    uv.x += sn * 0.03 * smoothstep(0.0, 0.2, abs(uv.y));
    vec3 l = vec3(LineSDF(uv, vec2(0.0), vec2(0.0, len), 0.0001));
    l = 0.1 / max(vec3(0.0), l) * tint;
    l = clamp(1.0 - exp(l * -0.02), 0.0, 1.0) * smoothstep(len - 0.01, 0.0, abs(uv.y));
    vec3 bolt = l;

    uv = Rotate(TAU * 0.125) * uv;
    sn = SimpleNoise(uv * 25.0 - t * 4.0 + vec2(ind * 2.3, 0.0), 2.0) * 2.0 - 1.0;
    uv.x += sn * uv.y * 0.8 * smoothstep(0.1, 0.25, len);
    len *= 0.5;
    l = vec3(LineSDF(uv, vec2(0.0), vec2(0.0, len), -0.001));
    l = 0.2 / max(vec3(0.0), l) * tint;
    l = clamp(1.0 - exp(l * -0.03), 0.0, 1.0) * smoothstep(len * 0.7, 0.0, abs(uv.y));
    bolt += l;

    float hz = 4.0 * time * TAU;
    float r = RandomFloat(vec2(ind)) * 0.5 * TAU;
    float flicker = sin(hz + r) * 0.5 + 0.5;
    return bolt * smoothstep(0.5, 0.0, flicker);
}

void main() {
    // Minecraft's GameTime spans 0..1 over 1200 seconds; convert it back to seconds.
    float time = GameTime * 1200.0;
    float chargeIndex = floor(texCoord0.x * 0.5);
    vec2 localTexCoord = vec2(texCoord0.x - chargeIndex * 2.0, texCoord0.y);
    time += chargeIndex * 11.731;

    // The visible effect keeps its original scale; the extra UV range is a
    // transparent safety margin so long bolts never touch the billboard edge.
    vec2 uv = (localTexCoord - 0.5) * 0.6;
    // No visible primitive can reach these corner pixels. Reject them before
    // any multi-octave noise work (about 24% of the billboard fragments).
    if (dot(uv, uv) > 0.087) discard;
    vec3 tint = max(vertexColor.rgb, vec3(0.012));
    vec3 col = vec3(0.0);

    float r = 0.02 * SimpleNoise(uv * 50.0 - vec2(0.0, mod(time, 200.0) * 5.0), 3.0);
    vec3 core = 0.6 / max(0.0, CircleSDF(uv, r)) * tint;
    core = 1.0 - exp(core * -0.05);
    col = core;
    vec3 lightning = vec3(0.0);

    float boltCount = floor(RandomFloat(vec2(floor(time / 0.2) + chargeIndex * 37.0)) * 2.0 + 3.5);
    for (float i = 0.0; i < 5.0; i++) {
        if (i >= boltCount) break;
        float angle = i * TAU / boltCount;
        angle += RandomFloat(vec2(boltCount + floor(time * 5.0 + i) + chargeIndex * 19.0)) * 0.5;
        lightning += Bolt(Rotate(angle) * uv,
                0.1 * RandomFloat(vec2(angle + chargeIndex * 7.0)) * 0.5 + 0.2,
                i + chargeIndex * 5.0, time, tint);
    }
    col += lightning;

    // Shadertoy's background is opaque, while a world-space charge needs an
    // explicit shape mask. Keep the round energy sphere and the actual bolt
    // channels independently; the inverse-distance background is transparent.
    float coreIntensity = max(core.r, max(core.g, core.b));
    float lightningIntensity = max(lightning.r, max(lightning.g, lightning.b));
    float sphereShape = 1.0 - smoothstep(0.055, 0.115, length(uv));
    float sphereCoverage = sphereShape * smoothstep(0.025, 0.085, coreIntensity);
    float lightningCoverage = smoothstep(0.018, 0.075, lightningIntensity);
    float coverage = max(sphereCoverage, lightningCoverage);
    float alpha = vertexColor.a * coverage;
    if (alpha < 0.004) discard;
    fragColor = vec4(col, alpha);
}
