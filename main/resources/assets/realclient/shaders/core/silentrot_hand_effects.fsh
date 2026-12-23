#version 330

in vec2 texCoord;
in vec2 texelSize;
out vec4 fragColor;

uniform sampler2D MaskSampler;
uniform sampler2D BlurSampler;

layout(std140) uniform HandsOverlayData {
    vec4 resolution;
    vec4 colorA;
    vec4 colorB;
    vec4 colorC;
    vec4 dynamics;
    vec4 options;
};

uint silentrotHashMix(uint h) {
    h = (h ^ (h >> 16u)) * 0x7feb352du;
    h = (h ^ (h >> 15u)) * 0x846ca68bu;
    return h ^ (h >> 16u);
}

uint silentrotHashBits(vec3 p) {
    uvec3 v = floatBitsToUint(p + vec3(0.0));
    v = ((v >> 16u) ^ v) * 0x45d9f3bu;
    v = ((v >> 16u) ^ v) * 0x45d9f3bu;
    return silentrotHashMix(v.x ^ (v.y * 0x9e3779b9u) ^ (v.z * 0x85ebca6bu));
}

float silentrotHashUnit(uint h) {
    return float(h >> 8u) * (1.0 / 16777216.0);
}

float hash21(vec2 p) {
    return silentrotHashUnit(silentrotHashBits(vec3(p, 0.0)));
}

float noise(vec2 value) {
    vec2 cell = floor(value);
    vec2 local = fract(value);
    local = local * local * (3.0 - 2.0 * local);
    float a = hash21(cell);
    float b = hash21(cell + vec2(1.0, 0.0));
    float c = hash21(cell + vec2(0.0, 1.0));
    float d = hash21(cell + vec2(1.0));
    return mix(mix(a, b, local.x), mix(c, d, local.x), local.y);
}

void renderFill(float mask, int effect) {
    if (mask < 0.01) discard;
    vec3 color = colorA.rgb;
    if (effect == 1) {
        float time = dynamics.x;
        vec2 position = texCoord * vec2(6.0, 10.0);
        float firstWarp = noise(position * 0.6 + vec2(time * 0.45, -time * 0.6));
        float secondWarp = noise(
            position * 1.3 + firstWarp * 2.2 + vec2(-time * 0.35, time * 0.5)
        );
        float value = noise(position + secondWarp * 2.4 + vec2(time * 0.2, -time * 0.7));
        float energy = smoothstep(0.15, 0.95, value);
        float vein = pow(energy, 2.5);
        color = mix(colorA.rgb * 0.3, colorA.rgb * 1.7, energy);
        color += colorA.rgb * vein * 0.9;
    } else if (effect == 2) {
        vec2 position = texCoord * vec2(5.0, 8.0);
        float time = dynamics.x * 0.55;
        float warp = sin(position.x * 1.4 + time) * 0.65
            + sin(position.y * 0.8 - position.x * 0.6 - time * 0.7) * 0.42;
        float wave = position.y * 1.5 + position.x * 0.75 + warp - time;
        float curtain = 0.5 + 0.5 * sin(wave);
        float ribbon = pow(0.5 + 0.5 * cos(wave * 2.7 + sin(position.x - time)), 12.0);
        float shimmer = pow(0.5 + 0.5 * sin(position.x * 5.0 + position.y * 2.0 - time * 1.4), 24.0) * ribbon;
        vec3 cool = colorA.rgb * 0.55;
        vec3 warm = mix(colorA.rgb, vec3(1.0), 0.28);
        color = mix(cool, warm, curtain) * (0.4 + 0.55 * curtain);
        color += mix(colorA.rgb, vec3(1.0), 0.7) * (ribbon * 0.75 + shimmer * 0.3);
    }
    float alpha = clamp(mask * resolution.z, 0.0, 1.0);
    if (alpha < 0.002) discard;
    fragColor = vec4(clamp(color, 0.0, 1.0), alpha);
}

void renderOutline(float center) {
    float thickness = max(0.5, resolution.w);
    vec2 texel = thickness / vec2(textureSize(MaskSampler, 0));
    float minimumAlpha = center;
    float maximumAlpha = center;
    const vec2 directions[8] = vec2[8](
        vec2(1.0, 0.0), vec2(-1.0, 0.0), vec2(0.0, 1.0), vec2(0.0, -1.0),
        vec2(0.707, 0.707), vec2(-0.707, 0.707),
        vec2(0.707, -0.707), vec2(-0.707, -0.707)
    );
    for (int index = 0; index < 8; index++) {
        float alpha = texture(MaskSampler, texCoord + directions[index] * texel).a;
        minimumAlpha = min(minimumAlpha, alpha);
        maximumAlpha = max(maximumAlpha, alpha);
    }
    float edge = smoothstep(0.05, 0.5, maximumAlpha - minimumAlpha);
    float alpha = edge * colorA.a;
    if (alpha < 0.004) discard;
    fragColor = vec4(colorA.rgb, alpha);
}

void renderHalo(float mask) {
    if (mask > 0.5 || colorA.a <= 0.0) discard;
    float tapScale = dynamics.z > 0.001 ? dynamics.z : 1.5;
    vec2 blurTexel = 1.0 / vec2(textureSize(BlurSampler, 0));
    vec2 corner = 2.0 * blurTexel * tapScale;
    float probe = texture(BlurSampler, texCoord).a
        + texture(BlurSampler, texCoord + corner).a
        + texture(BlurSampler, texCoord - corner).a
        + texture(BlurSampler, texCoord + vec2(corner.x, -corner.y)).a
        + texture(BlurSampler, texCoord + vec2(-corner.x, corner.y)).a;
    if (probe <= 0.0) discard;

    float alphaSum = 0.0;
    float weightSum = 0.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            float weight = exp(-float(x * x + y * y) / 3.38);
            alphaSum += texture(
                BlurSampler,
                texCoord + vec2(float(x), float(y)) * blurTexel * tapScale
            ).a * weight;
            weightSum += weight;
        }
    }
    float halo = alphaSum / weightSum;
    if (halo < 0.004) discard;
    float tailGate = smoothstep(0.004, 0.025, halo);
    vec3 tint = colorA.rgb;
    float luma = dot(tint, vec3(0.299, 0.587, 0.114));
    tint = clamp(luma + (tint - luma) * 1.5, 0.0, 1.0);
    float glow = pow(clamp(halo, 0.0, 1.0), 0.85);
    vec3 color = tint * (1.0 + glow * 0.7);
    float intensity = (1.0 - exp(-glow * 2.6)) * colorA.a * tailGate;
    vec2 pixel = texCoord * vec2(textureSize(MaskSampler, 0));
    float dither = (hash21(pixel) + hash21(pixel + 19.7) - 1.0) * (0.5 / 255.0);
    intensity = clamp(intensity + dither * smoothstep(0.0, 0.05, intensity), 0.0, 1.0);
    fragColor = vec4(color, intensity);
}

void main() {
    int effect = int(options.x + 0.5);
    float mask = texture(MaskSampler, texCoord).a;
    if (effect <= 2) {
        renderFill(mask, effect);
    } else if (effect == 3) {
        renderOutline(mask);
    } else {
        renderHalo(mask);
    }
}
