#version 150

in vec2 texCoord;
in vec2 texelSize;
out vec4 fragColor;
uniform sampler2D MaskSampler;
uniform sampler2D BlurSampler;

layout(std140) uniform HandsOverlayData {
    vec4 resolution; // width, height, opacity, outline width
    vec4 colorA;     // rgb, palette size
    vec4 colorB;
    vec4 colorC;
    vec4 dynamics;   // time, animation speed, unused, unused
    vec4 options;    // 0 static / 1 wave / 2 outline, outline, glow, animation
};

vec3 rgbToHsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + 1e-10)), d / (q.x + 1e-10), q.x);
}

vec3 hsvToRgb(vec3 c) {
    vec3 p = abs(fract(c.xxx + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}

vec3 vividMix(vec3 a, vec3 b, float t) {
    vec3 ah = rgbToHsv(a);
    vec3 bh = rgbToHsv(b);
    if (ah.y < 0.035) ah.x = bh.x;
    if (bh.y < 0.035) bh.x = ah.x;
    float delta = mod(bh.x - ah.x + 0.5, 1.0) - 0.5;
    return hsvToRgb(vec3(
        fract(ah.x + delta * t),
        mix(ah.y, bh.y, t),
        mix(ah.z, bh.z, t)));
}

vec3 paletteCycle(float p) {
    float count = colorA.a;
    p = fract(p);
    if (count < 1.5) return colorA.rgb;
    if (count < 2.5) {
        float q = p * 2.0;
        return q < 1.0
            ? vividMix(colorA.rgb, colorB.rgb, smoothstep(0.0, 1.0, q))
            : vividMix(colorB.rgb, colorA.rgb, smoothstep(0.0, 1.0, q - 1.0));
    }
    float q = p * 3.0;
    if (q < 1.0) return vividMix(colorA.rgb, colorB.rgb, smoothstep(0.0, 1.0, q));
    if (q < 2.0) return vividMix(colorB.rgb, colorC.rgb, smoothstep(0.0, 1.0, q - 1.0));
    return vividMix(colorC.rgb, colorA.rgb, smoothstep(0.0, 1.0, q - 2.0));
}

vec3 themeGradient(vec2 uv) {
    if (colorA.a < 1.5) return colorA.rgb;

    // The hand occupies a small part of the framebuffer. Keep one complete,
    // slowly deforming palette cycle inside it, then convolve that cycle with
    // seven wide taps. This makes neighbouring colours actually overlap
    // instead of being drawn as separate moving stripes.
    float warp = sin(uv.y * 5.2 + dynamics.x * 0.34) * 0.105
        + sin(uv.x * 6.4 - dynamics.x * 0.25) * 0.075
        + sin((uv.x - uv.y) * 8.0 + dynamics.x * 0.18) * 0.045;
    float p = fract(uv.x * 2.55 + uv.y * 1.10 + warp);

    vec3 mixed = paletteCycle(p) * 0.24;
    mixed += paletteCycle(p - 0.075) * 0.19;
    mixed += paletteCycle(p + 0.075) * 0.19;
    mixed += paletteCycle(p - 0.155) * 0.135;
    mixed += paletteCycle(p + 0.155) * 0.135;
    mixed += paletteCycle(p - 0.245) * 0.05;
    mixed += paletteCycle(p + 0.245) * 0.05;

    // RGB convolution gives a real colour mixture. Restore only the lost
    // chroma/value afterwards so cyan + violet stays vivid rather than grey.
    vec3 hsv = rgbToHsv(mixed);
    hsv.y = clamp(hsv.y * 1.38 + 0.10, 0.0, 1.0);
    hsv.z = clamp(hsv.z * 1.10 + 0.025, 0.0, 1.0);
    return hsvToRgb(hsv);
}

float outlineAlpha(vec2 uv, float width) {
    if (texture(MaskSampler, uv).r > 0.0) return 0.0;

    float alpha = 0.0;
    float thickness = max(1.0, width - 1.0);
    for (int x = -5; x <= 5; ++x) {
        for (int y = -5; y <= 5; ++y) {
            vec2 offset = vec2(float(x), float(y));
            float distanceToSample = length(offset);
            if (distanceToSample == 0.0 || distanceToSample > thickness + 0.5) continue;
            float nearby = texture(MaskSampler, uv + offset * texelSize).r;
            if (nearby > 0.0) {
                alpha = max(alpha, clamp(thickness - distanceToSample + 1.0, 0.0, 1.0) * nearby);
            }
        }
    }
    return alpha;
}

void main() {
    float mask = texture(MaskSampler, texCoord).r;
    vec3 theme = themeGradient(texCoord);
    if (options.x < 0.5) {
        // Blend only the material contribution so previously rendered effects survive.
        vec3 mirror = texture(BlurSampler, texCoord).rgb * theme;
        fragColor = vec4(mirror, mask * resolution.z);
        return;
    }

    if (options.x < 1.5) {
        // Exact Hands/Wave formula: a four-band black-to-selected-colour wave.
        float waveSpeed = 2.0 + max(dynamics.y, 0.0);
        float wave = sin(texCoord.y * 3.14159 * 4.0 - dynamics.x * waveSpeed) * 0.5 + 0.5;
        fragColor = vec4(theme * wave, mask * resolution.z);
        return;
    }

    float outline = options.y > 0.5 ? outlineAlpha(texCoord, resolution.w) : 0.0;
    float halo = options.z > 0.5 ? max(texture(BlurSampler, texCoord).r - mask, 0.0) : 0.0;
    float effectAlpha = max(outline, halo);
    if (effectAlpha <= 0.001) discard;

    float animation = options.w > 0.5 ? fract(texCoord.y + dynamics.x * dynamics.y) : 0.0;
    vec3 tinted = mix(theme, theme * 0.4, animation);
    fragColor = vec4(tinted, effectAlpha);
}
