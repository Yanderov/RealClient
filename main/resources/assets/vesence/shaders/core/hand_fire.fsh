#version 150

in vec2 texCoord;
in vec2 texelSize;
out vec4 fragColor;

uniform sampler2D BlurSampler;
uniform sampler2D MaskSampler;
uniform sampler2D InfluenceSampler;

layout(std140) uniform HandFireData {
    vec4 resolution;
    vec4 glowColor;
    vec4 settings;
    vec4 settings2;
};

float sampleMask(vec2 uv) {
    vec2 safeUv = clamp(uv, vec2(0.0), vec2(1.0));
    float topFade = smoothstep(0.012, 0.075, 1.0 - safeUv.y);
    return texture(MaskSampler, safeUv).r * topFade;
}

float edgeMask(vec2 uv) {
    float c = sampleMask(uv);
    float e = 0.0;
    e += abs(c - sampleMask(uv + vec2(texelSize.x, 0.0)));
    e += abs(c - sampleMask(uv + vec2(-texelSize.x, 0.0)));
    e += abs(c - sampleMask(uv + vec2(0.0, texelSize.y)));
    e += abs(c - sampleMask(uv + vec2(0.0, -texelSize.y)));
    return clamp(e * 0.9, 0.0, 1.0);
}

void main() {
    // The same conservative region used by the trail contains the current
    // mask, temporal trail and enough padding for every blur lookup.
    if (texture(InfluenceSampler, texCoord).r < 0.5) discard;

    float topDistance = (resolution.y - gl_FragCoord.y) / max(resolution.y, 1.0);
    float topEdgeFade = smoothstep(0.012, 0.085, topDistance);
    vec4 smoke = texture(BlurSampler, texCoord);

    float intensity = clamp(resolution.w, 0.0, 1.5);
    float softness = clamp(settings.w, 0.4, 2.5);
    float blurSetting = clamp(settings2.x, 0.2, 3.0);
    float smokeSetting = clamp(settings2.y, 0.0, 0.8);
    float mask = sampleMask(texCoord);
    float edge = edgeMask(texCoord);
    float activity = clamp(settings2.z, 0.0, 1.0);
    float trail = clamp(smoke.a, 0.0, 1.0);
    float softMix = clamp((softness - 0.4) / 2.1, 0.0, 1.0);
    float blurMix = clamp((blurSetting - 0.2) / 2.8, 0.0, 1.0);
    float bloom = pow(trail, mix(0.78, 0.48, softMix));
    float aura = smoothstep(0.012, mix(0.24, 0.38, blurMix), trail);
    float smokeAlpha = clamp(max(bloom * 0.62, aura * 0.38), 0.0, 0.76);
    smokeAlpha *= 0.84 + intensity * 0.46 + smokeSetting * 0.35 + activity * 0.12 + softMix * 0.14;
    smokeAlpha = clamp(smokeAlpha, 0.0, 0.86);
    smokeAlpha = smokeAlpha < 0.005 ? 0.0 : smokeAlpha;
    smokeAlpha *= 1.0 - mask * 0.18;
    smokeAlpha *= topEdgeFade;

    vec3 smokeColor = clamp(smoke.rgb * (1.18 + smokeSetting * 0.24), 0.0, 1.0);
    vec3 contribution = smokeColor * smokeAlpha;
    contribution += smokeColor * edge * bloom * (0.11 + intensity * 0.10) * (1.0 - softMix * 0.28) * topEdgeFade;
    if (max(contribution.r, max(contribution.g, contribution.b)) <= 0.0001) discard;
    fragColor = vec4(clamp(contribution, 0.0, 1.0), 0.0);
}
