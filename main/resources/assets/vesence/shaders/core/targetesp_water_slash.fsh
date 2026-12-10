#version 330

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

#define MOD3 vec3(.1031, .11369, .13787)

vec3 hash33(vec3 p3) {
    p3 = fract(p3 * MOD3);
    p3 += dot(p3, p3.yxz + 19.19);
    return -1.0 + 2.0 * fract(vec3((p3.x + p3.y) * p3.z,
        (p3.x + p3.z) * p3.y, (p3.y + p3.z) * p3.x));
}

float simplexNoise(vec3 p) {
    const float K1 = 0.333333333;
    const float K2 = 0.166666667;
    vec3 i = floor(p + (p.x + p.y + p.z) * K1);
    vec3 d0 = p - (i - (i.x + i.y + i.z) * K2);
    vec3 e = step(vec3(0.0), d0 - d0.yzx);
    vec3 i1 = e * (1.0 - e.zxy);
    vec3 i2 = 1.0 - e.zxy * (1.0 - e);
    vec3 d1 = d0 - (i1 - K2);
    vec3 d2 = d0 - (i2 - 2.0 * K2);
    vec3 d3 = d0 - (1.0 - 3.0 * K2);
    vec4 h = max(0.6 - vec4(dot(d0, d0), dot(d1, d1), dot(d2, d2), dot(d3, d3)), 0.0);
    vec4 n = h * h * h * h * vec4(dot(d0, hash33(i)), dot(d1, hash33(i + i1)),
        dot(d2, hash33(i + i2)), dot(d3, hash33(i + 1.0)));
    return dot(vec4(31.316), n);
}

vec2 noise2(vec3 p) {
    return vec2(simplexNoise(p), simplexNoise(p + vec3(1.0)));
}

vec2 hash21(float p) {
    vec3 p3 = fract(vec3(p) * vec3(.1031, .1030, .0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float sdCircle(vec2 p, float r) {
    return length(p) - r;
}

float smoothSubtract(float d1, float d2, float k) {
    float h = clamp(0.5 - 0.5 * (d2 + d1) / k, 0.0, 1.0);
    return mix(d2, -d1, h) + k * h * (1.0 - h);
}

float erode(float d, float size, vec2 p, float seed) {
    for (int i = 1; i < 5; i++) {
        vec2 cell = vec2(size);
        vec2 q = p + hash21(float(i) + seed * 7.13) * size * 10.0;
        q -= cell * round(q / cell);
        d = smoothSubtract(sdCircle(q, size * 0.2), d, 0.02);
    }
    return d;
}

vec2 distortSlash(vec2 p, float time, float seed) {
    // Same three noise octaves and ratios as the supplied Water Slash shader.
    p += noise2(vec3(p * 0.5, time * 0.2 + seed)).xy * 0.4;
    p += noise2(vec3(p, time * 0.2 + seed)).xy * 0.2;
    p += noise2(vec3(p * 5.0, time * 0.2 + seed)).xy * 0.05;
    return p;
}

float slashDistance(vec2 p, float width, float time, float seed, float wave, float slashRadius) {
    vec2 uv = p * vec2(1.0, 1.0 / width);
    float travel = wave < 0.5 ? time * 3.0 : -time * 3.35;
    uv.x = mod(uv.x + travel + seed * 0.5 + wave * 1.31, 4.0);
    uv.x -= 0.5;
    return sdCircle(uv, slashRadius);
}

void main() {
    float wave = floor(texCoord0.x * 0.5);
    float u = texCoord0.x - wave * 2.0;
    float time = GameTime * 1200.0;
    vec2 p = vec2(u * 4.0, (texCoord0.y * 2.0 - 1.0) * 0.18);
    // Red is a per-wave control channel. Base keeps 1.0 (the original 0.5 radius), while
    // Рассечение breathes between smaller compact cuts without changing shader quality.
    float slashRadius = mix(0.245, 0.50, vertexColor.r);

    vec3 coreC = vec3(0.0941, 0.8314, 0.7961);
    vec3 glowC = vec3(0.0275, 0.0549, 0.5529);
    vec3 lightC = vec3(0.7176, 0.7804, 0.7647);
    vec3 col = vec3(0.0);
    float coverage = 0.0;

    for (int layer = 0; layer < 3; layer++) {
        float seed = float(layer) + wave * 2.71;
        // Distortion is width-independent. Reusing it halves simplex work with identical pixels.
        vec2 distorted = distortSlash(p, time, seed);
        float d = slashDistance(distorted, wave < 0.5 ? 0.050 : 0.043,
                time, seed, wave, slashRadius);
        float outer = smoothstep(-0.5, 0.0, -d);
        float core = smoothstep(0.0, 0.1, -d);
        col += glowC * outer;
        col += coreC * core;

        vec3 m = vec3(distorted,
                slashDistance(distorted, wave < 0.5 ? 0.20 : 0.16,
                        time, seed, wave, slashRadius * 1.035));
        m.y *= 5.0;
        m.z = erode(m.z, 1.0, m.xy, seed);
        m.z = erode(m.z, 0.5, m.xy, seed + 3.0);
        float whiteCut = smoothstep(-0.008, 0.008, -m.z);
        col += lightC * whiteCut;
        coverage = max(coverage, max(outer * 0.42 + core * 0.58, whiteCut));
    }

    // Deterministic liquid flicker replaces the source shader's near-random whole-frame hash.
    float flicker = 0.82 + 0.18 * sin(time * 17.0 + wave * 4.3 + simplexNoise(vec3(p * 2.0, time)) * 2.0);
    col *= flicker;
    col = pow(max(col, vec3(0.0)), vec3(0.4545));
    float alpha = clamp(coverage * vertexColor.a, 0.0, 1.0);
    if (alpha < 0.012) discard;
    fragColor = vec4(col * vertexColor.a, alpha);
}
