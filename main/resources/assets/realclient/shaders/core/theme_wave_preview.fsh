#version 150

in vec2 vPixelPos;

uniform vec4 uBounds; // x, y, width, height in framebuffer pixels
uniform vec3 uColorA;
uniform vec3 uColorB;
uniform vec3 uColorC;
uniform int uColorCount;
uniform int uSingleColor;
uniform float uTime;
uniform float uPhase;
uniform float uOpacity;
uniform float uRadius;
uniform int uSquircle;
uniform float uSquirt;
uniform vec4 uClipBounds; // x, y, width, height in framebuffer pixels
uniform int uWaveMode;
uniform int uWarpActive;
uniform vec4 uWarpBounds;
uniform vec4 uWarpParams;

out vec4 fragColor;

vec3 rgbToHsv(vec3 color) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(color.bg, K.wz), vec4(color.gb, K.xy), step(color.b, color.g));
    vec4 q = mix(vec4(p.xyw, color.r), vec4(color.r, p.yzx), step(p.x, color.r));
    float d = q.x - min(q.w, q.y);
    float e = 1.0e-10;
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + e)), d / (q.x + e), q.x);
}

vec3 hsvToRgb(vec3 color) {
    vec3 p = abs(fract(color.xxx + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return color.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), color.y);
}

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

float roundedMask(vec2 local, vec2 size, float radius) {
    vec2 halfSize = size * 0.5;
    vec2 point = local - halfSize;
    vec2 dx = dFdx(local);
    vec2 dy = dFdy(local);
    float pixel = 0.5 * (length(dx) + length(dy)) + 1e-6;
    // Always supersample the edge. The old circle fast-path evaluated one
    // distance per fragment, which became visibly stair-stepped when the GUI
    // transform landed between framebuffer pixels or the circle was small.
    vec2 offsets[8] = vec2[8](
        vec2(-0.35, -0.35), vec2(0.35, -0.35), vec2(0.35, 0.35), vec2(-0.35, 0.35),
        vec2(-0.12, -0.12), vec2(0.12, -0.12), vec2(0.12, 0.12), vec2(-0.12, 0.12)
    );
    float coverage = 0.0;
    for (int i = 0; i < 8; i++) {
        float distance = roundedBoxSdf(
            point + dx * offsets[i].x + dy * offsets[i].y,
            halfSize, radius);
        coverage += 1.0 - smoothstep(-pixel * 0.72, pixel * 1.18, distance);
    }
    return coverage * 0.125;
}

float squircleSdf(vec2 point, vec2 size, float radius, float smoothness) {
    vec2 halfSize = size * 0.5;
    radius = min(radius, halfSize.x);
    vec2 q = abs(point) - halfSize + radius;
    vec2 outside = max(q, 0.0);
    float exponent = max(smoothness, 2.0);
    float distanceOutside = (abs(exponent - 2.0) < 0.01)
        ? length(outside)
        : pow(pow(outside.x, exponent) + pow(outside.y, exponent),
              1.0 / exponent);
    return min(max(q.x, q.y), 0.0) + distanceOutside - radius;
}

float surfaceMask(vec2 local, vec2 size, float radius) {
    if (uSquircle == 0) {
        return roundedMask(local, size, radius);
    }
    vec2 point = local - size * 0.5;
    float distance = squircleSdf(point, size, radius, uSquirt);
    float smoothing = max(fwidth(distance), 0.5);
    return 1.0 - smoothstep(-smoothing, smoothing, distance);
}

float softBlob(vec2 uv, vec2 center, vec2 spread) {
    vec2 delta = (uv - center) / spread;
    return exp(-dot(delta, delta) * 1.42);
}

vec3 vividMix(vec3 firstColor, vec3 secondColor, float amount) {
    vec3 firstHsv = rgbToHsv(firstColor);
    vec3 secondHsv = rgbToHsv(secondColor);

    // Hue is meaningless for almost-white stops. Borrow the neighboring hue
    // so Ice and other pale palettes do not flash red while interpolating.
    if (firstHsv.y < 0.035) firstHsv.x = secondHsv.x;
    if (secondHsv.y < 0.035) secondHsv.x = firstHsv.x;

    float hueDelta = mod(secondHsv.x - firstHsv.x + 0.5, 1.0) - 0.5;
    float hue = fract(firstHsv.x + hueDelta * amount);
    float saturation = mix(firstHsv.y, secondHsv.y, amount);
    float brightness = mix(firstHsv.z, secondHsv.z, amount);
    return hsvToRgb(vec3(hue, saturation, brightness));
}

vec3 paletteGradient(float position) {
    position = clamp(position, 0.0, 1.0);
    if (uColorCount <= 1) return uColorA;
    if (uColorCount == 2) {
        return vividMix(uColorA, uColorB, smoothstep(0.0, 1.0, position));
    }

    if (position < 0.5) {
        return vividMix(
            uColorA, uColorB,
            smoothstep(0.0, 1.0, position * 2.0));
    }
    return vividMix(
        uColorB, uColorC,
        smoothstep(0.0, 1.0, position * 2.0 - 1.0));
}

vec3 paletteField(vec2 uv, float motion, out float energy) {
    // The orbiting fields distort one continuous palette. They never replace
    // the palette with separate spots, so all source colors form one gradient.
    vec2 centerA = vec2(
        0.20 + cos(motion * 0.83) * 0.18,
        0.48 + sin(motion * 1.07) * 0.31);
    vec2 centerB = vec2(
        0.72 + cos(motion * 0.67 + 2.18) * 0.22,
        0.47 + sin(motion * 0.91 + 2.18) * 0.29);
    vec2 centerC = vec2(
        0.50 + cos(motion * 0.76 + 4.36) * 0.31,
        0.54 + sin(motion * 0.71 + 4.36) * 0.27);

    // The mirrored secondary lobes form soft trails behind the main orbs.
    float weightA = softBlob(uv, centerA, vec2(0.34, 0.52))
        + softBlob(uv, vec2(1.0) - centerA, vec2(0.48, 0.72)) * 0.26;
    float weightB = softBlob(uv, centerB, vec2(0.34, 0.52))
        + softBlob(uv, vec2(1.0) - centerB, vec2(0.48, 0.72)) * 0.26;
    float weightC = softBlob(uv, centerC, vec2(0.34, 0.52))
        + softBlob(uv, vec2(1.0) - centerC, vec2(0.48, 0.72)) * 0.26;

    if (uColorCount <= 1) {
        weightB = 0.0;
        weightC = 0.0;
    } else if (uColorCount <= 2) {
        weightC = 0.0;
    }

    energy = max(0.001, weightA + weightB + weightC);
    float orbitWarp = (weightA - weightB) * 0.055;
    if (uColorCount > 2) {
        orbitWarp += (weightC - (weightA + weightB) * 0.5) * 0.035;
    }
    float fluidWarp =
        sin(uv.y * 6.4 + motion * 1.13) * 0.035
        + sin(uv.x * 5.2 - uv.y * 3.1 - motion * 0.71) * 0.018;
    float gradientPosition = clamp(uv.x + orbitWarp + fluidWarp, 0.0, 1.0);

    vec3 gradientColor = paletteGradient(gradientPosition);
    float overlap = min(1.0, energy * 0.44);
    return min(vec3(1.0), gradientColor * (0.92 + overlap * 0.13));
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
    float mask = surfaceMask(local, uBounds.zw, radius);
    if (mask < 0.002) discard;

    float motion = uTime * 0.34 + uPhase;
    float wave = 0.57
        + sin(uv.x * 9.58 + motion * 2.10) * 0.045
        + sin(uv.x * 19.16 + motion * 1.20) * 0.009
        + sin(uv.x * 4.10 - motion * 0.72) * 0.006;

    float fieldEnergy;
    vec3 color = paletteField(uv, motion, fieldEnergy);
    if (uSingleColor == 1) {
        float shimmer = 0.5 + 0.5 * sin(
            uv.x * 8.0 - motion * 0.72
            + sin(uv.y * 4.0 + motion * 0.31));
        vec3 hsv = rgbToHsv(uColorA);
        hsv.x = fract(hsv.x + sin(uv.x * 5.0 + motion * 0.35) * 0.008);
        hsv.y = clamp(hsv.y * (0.93 + shimmer * 0.10), 0.0, 1.0);
        hsv.z = clamp(
            hsv.z * (0.76 + shimmer * 0.28)
            + pow(shimmer, 5.0) * 0.035, 0.0, 1.0);
        color = hsvToRgb(hsv);
    } else {
        vec3 hsv = rgbToHsv(color);
        // Preserve a vivid transition; never bleach the overlap to white.
        hsv.y = clamp(hsv.y * 1.06 + 0.025, 0.0, 1.0);
        hsv.z = clamp(hsv.z * 1.035, 0.0, 1.0);
        color = hsvToRgb(hsv);
    }

    float sheen = softBlob(
        uv,
        vec2(0.50 + cos(motion * 0.52) * 0.35,
             0.50 + sin(motion * 0.62) * 0.26),
        vec2(0.25, 0.46));
    color = mix(color, min(vec3(1.0), color * 1.22), sheen * 0.18);

    float depth = clamp((uv.y - wave) / max(0.001, 1.0 - wave), 0.0, 1.0);
    vec3 finalColor = color * mix(1.02, 0.82, depth);
    float liquid = smoothstep(
        wave - fwidth(uv.y) * 1.4,
        wave + fwidth(uv.y) * 1.4,
        uv.y);

    if (uWaveMode == 0) {
        liquid = 1.0;
        finalColor *= 0.72 + min(1.0, fieldEnergy * 0.36) * 0.28;
    } else {
        // The selection preview is intentionally more legible than the large
        // rectangular wave: a moving highlight follows the liquid edge and a
        // gentle brightness pulse makes the animation readable at small
        // circular sizes without washing out the palette.
        float edge = exp(-abs(uv.y - wave) * 72.0);
        float edgeMotion = 0.5 + 0.5 * sin(uv.x * 12.0 - motion * 2.4);
        finalColor = mix(finalColor,
                min(vec3(1.0), finalColor * (1.22 + edgeMotion * 0.12)),
                edge * (0.28 + edgeMotion * 0.18));
        finalColor *= 0.94 + 0.06 * (0.5 + 0.5 * sin(motion * 2.1));
    }

    float alpha = mask * uOpacity * liquid;
    fragColor = vec4(finalColor * alpha, alpha);
}
