#version 150

in vec2 texCoord;
in vec2 texelSize;

out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D MaskCurrentSampler;
uniform sampler2D TrailAccumSampler;
uniform sampler2D BlurredSceneSampler;

layout(std140) uniform ShadowTrailData {
    vec4 resolution;   // width, height, opacity, softness
    vec4 shadowColor;  // r, g, b, a
    vec4 settings;     // trailIntensity, time, blurAmount, 0
    vec4 fireShape;    // height, sharpness, inner fill, theme strength
    vec4 fireStyle;    // distortion, lift, waves, additive
    vec4 fireFlags;    // draw hand, smear hand, unused, unused
};

// Noise functions for fire
float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);

    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));

    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float value = 0.0;
    float amplitude = 0.5;
    float frequency = 1.0;
    for (int i = 0; i < 4; i++) {
        value += amplitude * noise(p * frequency);
        frequency *= 2.1;
        amplitude *= 0.5;
    }
    return value;
}

void main() {
    vec4 scene = texture(SceneSampler, texCoord);
    float currentMask = texture(MaskCurrentSampler, texCoord).r;
    float trail = texture(TrailAccumSampler, texCoord).r;

    // Preserve the hand and item pixels exactly.  The history only appears in
    // the area that the current silhouette has already left behind.
    float outsideHand = 1.0 - smoothstep(0.001, 0.055, currentMask);
    float history = trail * outsideHand;
    float trailAlpha = smoothstep(0.006, 0.18, history * settings.x) * outsideHand;
    if (trailAlpha <= 0.001) {
        discard;
    }

    float alpha = trailAlpha * min(0.62, resolution.z * 1.18);
    vec3 softShadow = mix(scene.rgb * 0.52, shadowColor.rgb * 0.34, 0.16);
    fragColor = vec4(softShadow, alpha);
}
