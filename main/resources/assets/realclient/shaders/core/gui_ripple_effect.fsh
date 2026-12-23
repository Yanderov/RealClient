#version 150

const int MAX_RIPPLES = 8;
const float EffectDuration = 1.2;
const float EffectFadeInTimeFactor = 0.5;
const float EffectWidth = 0.4;
const float EffectMaxTexelOffset = 20.0;
const float EffectRadius = 0.72;

uniform sampler2D uSource;
uniform vec2 uResolution;
uniform int uRippleCount;
uniform vec2 uCenters[MAX_RIPPLES];
uniform float uTimes[MAX_RIPPLES];

in vec2 vUv;
out vec4 fragColor;

vec2 GetOffsetFromCenter(vec2 screenCoords, vec2 screenSize, vec2 center) {
    vec2 halfScreenSize = screenSize / 2.0;
    return (screenCoords - center) / min(halfScreenSize.x, halfScreenSize.y);
}

vec2 GetDistortionTexelOffset(vec2 offsetDirection, float offsetDistance, float time) {
    float progress = clamp(time / EffectDuration, 0.0, 1.0);

    float wavePosition = progress * EffectRadius;
    float halfWidth = EffectWidth * EffectRadius / 2.0;
    float lower = 1.0 - smoothstep(wavePosition - halfWidth, wavePosition, offsetDistance);
    float upper = smoothstep(wavePosition, wavePosition + halfWidth, offsetDistance);
    float band = 1.0 - (upper + lower);

    float strength = 1.0 - progress;
    float fadeStrength = smoothstep(0.0, EffectFadeInTimeFactor, progress);
    // Long smooth fade-out removes the visible pop at the end of the wave.
    float endFade = 1.0 - smoothstep(0.68, 1.0, progress);
    float distortion = band * strength * fadeStrength * endFade;

    return distortion * offsetDirection * EffectMaxTexelOffset;
}

vec4 GetTextureOffset(vec2 coords, vec2 textureSize, vec2 texelOffset) {
    vec2 texelSize = 1.0 / textureSize;
    // Ripple calculations use top-left screen coordinates, while OpenGL
    // texture V points upward.
    vec2 uvOffset = vec2(texelOffset.x, -texelOffset.y);
    vec2 offsetCoords = coords + texelSize * uvOffset;

    vec2 halfTexelSize = texelSize / 2.0;
    vec2 clampedOffsetCoords = clamp(offsetCoords, halfTexelSize, 1.0 - halfTexelSize);
    return texture(uSource, clampedOffsetCoords);
}

void main() {
    vec2 screenCoords = vec2(vUv.x * uResolution.x, (1.0 - vUv.y) * uResolution.y);
    vec2 combinedOffset = vec2(0.0);

    for (int i = 0; i < MAX_RIPPLES; i++) {
        if (i >= uRippleCount) break;

        vec2 offsetFromCenter = GetOffsetFromCenter(screenCoords, uResolution, uCenters[i]);
        float offsetDistance = length(offsetFromCenter);
        vec2 offsetDirection = offsetDistance > 0.0001
                ? normalize(-offsetFromCenter)
                : vec2(0.0);
        combinedOffset += GetDistortionTexelOffset(
                offsetDirection,
                offsetDistance,
                uTimes[i]
        );
    }

    // Repeated clicks may overlap at the same point. Keep the combined
    // refraction bounded so rapid clicking never tears the whole framebuffer.
    float combinedLength = length(combinedOffset);
    if (combinedLength > EffectMaxTexelOffset * 1.35) {
        combinedOffset *= (EffectMaxTexelOffset * 1.35) / combinedLength;
    }

    fragColor = GetTextureOffset(vUv, uResolution, combinedOffset);
}
