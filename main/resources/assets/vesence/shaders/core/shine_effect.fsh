#version 150

in vec2 vPixelPos;

uniform vec4 uBounds;
uniform vec4 uClipBounds;
uniform float uOpacity;
uniform float uRadius;
uniform float uTime;
uniform int uWarpActive;
uniform vec4 uWarpBounds;
uniform vec4 uWarpParams;

out vec4 fragColor;

float roundedBoxSdf(vec2 point, vec2 halfSize, float radius) {
    float minHalf = min(halfSize.x, halfSize.y);
    if (radius >= minHalf - 0.5) {
        vec2 offset = max(halfSize - vec2(minHalf), vec2(0.0));
        return length(max(abs(point) - offset, vec2(0.0))) - minHalf;
    }
    vec2 inset = max(halfSize - vec2(radius), vec2(0.0));
    vec2 q = abs(point) - inset;
    return length(max(q, vec2(0.0)))
        + min(max(q.x, q.y), 0.0) - radius;
}

float roundedMask(vec2 local, vec2 size, float radius) {
    vec2 halfSize = size * 0.5;
    vec2 point = local - halfSize;
    float distance = roundedBoxSdf(point, halfSize, radius);
    float antialias = max(fwidth(distance), 0.75);
    return 1.0 - smoothstep(-antialias * 0.5, antialias, distance);
}

float easeInOut(float value) {
    return 0.5 - 0.5 * cos(clamp(value, 0.0, 1.0) * 3.14159265);
}

float blurBand(float coordinate, float center, float coreWidth, float blurWidth) {
    float distance = abs(coordinate - center);
    float glow = 1.0 - smoothstep(coreWidth, coreWidth + blurWidth, distance);
    return glow * glow * glow * 0.8;
}

float sweepingDiagonalShine(float diagonal, float progress) {
    float sweep = mix(-0.45, 2.45, progress);
    float haze = blurBand(diagonal, sweep, 0.085, 0.45);
    float glow = blurBand(diagonal, sweep, 0.065, 0.32);
    float core = blurBand(diagonal, sweep, 0.035, 0.12);
    return haze * 0.18 + glow * 0.15 + core * 0.05;
}

void main() {
    vec2 sourcePixelPos = vPixelPos;
    if (uWarpActive == 1) {
        float verticalScale = max(uWarpParams.z, 0.0001);
        float targetBottom = uWarpBounds.y + uWarpBounds.w + uWarpParams.w;
        float targetTop = targetBottom - uWarpBounds.w * verticalScale;
        float normalizedY = (vPixelPos.y - targetTop)
            / (uWarpBounds.w * verticalScale);
        float sourceY = uWarpBounds.y + normalizedY * uWarpBounds.w;
        float widthScale = mix(
            uWarpParams.x, uWarpParams.y, clamp(normalizedY, 0.0, 1.0));
        float centerX = uWarpBounds.x + uWarpBounds.z * 0.5;
        sourcePixelPos = vec2(
            centerX + (vPixelPos.x - centerX) / max(widthScale, 0.0001),
            sourceY);
    }

    if (sourcePixelPos.x < uClipBounds.x || sourcePixelPos.y < uClipBounds.y
            || sourcePixelPos.x >= uClipBounds.x + uClipBounds.z
            || sourcePixelPos.y >= uClipBounds.y + uClipBounds.w) {
        discard;
    }

    vec2 local = sourcePixelPos - uBounds.xy;
    if (local.x < 0.0 || local.y < 0.0
            || local.x >= uBounds.z || local.y >= uBounds.w) {
        discard;
    }

    vec2 uv = local / uBounds.zw;
    float radius = min(uRadius, min(uBounds.z, uBounds.w) * 0.5);
    float mask = roundedMask(local, uBounds.zw, radius);
    if (mask < 0.002) discard;

    float cycle = mod(uTime * 0.35, 2.0);
    float phase = floor(cycle);
    float progress = easeInOut(fract(cycle));
    float diagonal = phase < 0.5
        ? uv.x + uv.y
        : (1.0 - uv.x) + uv.y;
    float stripe = sweepingDiagonalShine(diagonal, progress);

    vec2 halfSize = uBounds.zw * 0.5;
    float edgeDistance = abs(roundedBoxSdf(local - halfSize, halfSize, radius));
    stripe *= smoothstep(0.0, min(uBounds.z, uBounds.w) * 0.12, edgeDistance);

    float alpha = mask * clamp(stripe * 1.5 * uOpacity, 0.0, 0.55);
    if (alpha < 0.001) discard;
    fragColor = vec4(vec3(alpha), alpha);
}
