#version 150

in vec2 vPixelPos;

uniform vec4 uBounds;     // x, y, width, height in framebuffer pixels
uniform vec4 uClipBounds; // active Renderer2D clip in framebuffer pixels
uniform vec3 uColorA;
uniform vec3 uColorB;
uniform float uOpacity;
uniform float uRadius;
uniform float uTime;
uniform float uSpeed;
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
    return length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
}

// Mirrors the 8-sample mask used by the regular Renderer2D rect shader.
float roundedMask(vec2 local, vec2 size, float radius) {
    vec2 halfSize = size * 0.5;
    vec2 point = local - halfSize;
    vec2 dx = dFdx(local);
    vec2 dy = dFdy(local);
    float pixel = 0.5 * (length(dx) + length(dy)) + 1e-6;
    float minHalf = min(halfSize.x, halfSize.y);

    if (radius >= minHalf - 0.5) {
        float distance = roundedBoxSdf(point, halfSize, radius);
        return 1.0 - smoothstep(-pixel * 0.5, pixel, distance);
    }

    vec2 offsets[8] = vec2[8](
        vec2(-0.35, -0.35), vec2(0.35, -0.35), vec2(0.35, 0.35), vec2(-0.35, 0.35),
        vec2(-0.12, -0.12), vec2(0.12, -0.12), vec2(0.12, 0.12), vec2(-0.12, 0.12)
    );
    float coverage = 0.0;
    for (int i = 0; i < 8; i++) {
        float distance = roundedBoxSdf(point + dx * offsets[i].x + dy * offsets[i].y, halfSize, radius);
        coverage += 1.0 - smoothstep(-pixel * 0.5, pixel, distance);
    }
    return coverage * 0.125;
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
            || sourcePixelPos.x > uClipBounds.x + uClipBounds.z
            || sourcePixelPos.y > uClipBounds.y + uClipBounds.w) {
        discard;
    }

    vec2 local = sourcePixelPos - uBounds.xy;
    if (local.x < 0.0 || local.y < 0.0 || local.x > uBounds.z || local.y > uBounds.w) discard;

    float radius = min(uRadius, min(uBounds.z, uBounds.w) * 0.5);
    float mask = roundedMask(local, uBounds.zw, radius);
    if (mask < 0.002) discard;

    float progress = clamp(local.x / uBounds.z, 0.0, 1.0);
    // Identical looping rule to the two-color animated text gradient: A -> B -> A.
    float phase = fract(progress + (uTime / 6.0) * uSpeed);
    float colorProgress = 1.0 - abs(phase * 2.0 - 1.0);
    vec3 color = mix(uColorA, uColorB, colorProgress);
    float alpha = mask * uOpacity;
    fragColor = vec4(color * alpha, alpha);
}
