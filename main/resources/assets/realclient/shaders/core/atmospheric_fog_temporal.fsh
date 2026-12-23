#version 150

in vec2 uv;
out vec4 fragColor;

uniform sampler2D CurrentSampler;
uniform sampler2D HistorySampler;
uniform sampler2D DepthSampler;

layout(std140) uniform FogTemporalData {
    mat4 InvProjection;
    mat4 InvView;
    mat4 PreviousViewProjection;
    vec4 CurrentCameraFar;
    vec4 PreviousCameraBlend;
    vec4 VolumeFullResolution;
    vec4 TemporalMeta;
};

vec3 reconstructRelative(vec2 coord, float depth) {
    vec4 clip = vec4(coord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = InvProjection * clip;
    view /= max(abs(view.w), 0.00001);
    return (InvView * vec4(view.xyz, 1.0)).xyz;
}

vec4 stableCurrentFrame(vec2 coord, vec4 center) {
    vec2 texel = 1.0 / max(VolumeFullResolution.xy, vec2(1.0));
    vec3 signal = center.rga * 4.0;
    signal += texture(CurrentSampler, clamp(coord + vec2(texel.x, 0.0), 0.001, 0.999)).rga;
    signal += texture(CurrentSampler, clamp(coord - vec2(texel.x, 0.0), 0.001, 0.999)).rga;
    signal += texture(CurrentSampler, clamp(coord + vec2(0.0, texel.y), 0.001, 0.999)).rga;
    signal += texture(CurrentSampler, clamp(coord - vec2(0.0, texel.y), 0.001, 0.999)).rga;
    signal *= 0.125;
    return vec4(signal.rg, center.b, signal.b);
}

void main() {
    vec4 current = texture(CurrentSampler, uv);
    if (TemporalMeta.x < 0.5 || PreviousCameraBlend.w <= 0.001) {
        fragColor = stableCurrentFrame(uv, current);
        return;
    }

    float rawDepth = texture(DepthSampler, uv).r;
    vec3 relative = reconstructRelative(uv, rawDepth >= 0.99998 ? 0.99999 : rawDepth);
    if (rawDepth >= 0.99998) relative = normalize(relative) * CurrentCameraFar.w;
    vec3 worldPosition = CurrentCameraFar.xyz + relative;
    vec3 previousRelative = worldPosition - PreviousCameraBlend.xyz;
    vec4 previousClip = PreviousViewProjection * vec4(previousRelative, 1.0);
    if (previousClip.w <= 0.0001) {
        fragColor = stableCurrentFrame(uv, current);
        return;
    }

    vec2 previousUv = previousClip.xy / previousClip.w * 0.5 + 0.5;
    if (any(lessThan(previousUv, vec2(0.001))) || any(greaterThan(previousUv, vec2(0.999)))) {
        fragColor = stableCurrentFrame(uv, current);
        return;
    }

    vec4 history = texture(HistorySampler, previousUv);
    // Compare history with the distance the same world point had from the
    // previous camera. Comparing two unrelated current/previous pixel depths
    // rejected valid history on every forward movement.
    float expectedPreviousDepth = rawDepth >= 0.99998
            ? 1.0
            : clamp(length(previousRelative) / max(CurrentCameraFar.w, 1.0), 0.0, 1.0);
    float depthDifference = abs(history.b - expectedPreviousDepth);
    float validDepth = 1.0 - smoothstep(TemporalMeta.z, TemporalMeta.z * 3.0, depthDifference);

    vec2 texel = 1.0 / max(VolumeFullResolution.xy, vec2(1.0));
    vec3 currentSignal = current.rga;
    vec3 historySignal = history.rga;
    vec3 minimumValue = currentSignal;
    vec3 maximumValue = currentSignal;
    vec2 offsets[4] = vec2[](vec2(1, 0), vec2(-1, 0), vec2(0, 1), vec2(0, -1));
    for (int index = 0; index < 4; ++index) {
        vec3 sampleValue = texture(CurrentSampler, uv + offsets[index] * texel).rga;
        minimumValue = min(minimumValue, sampleValue);
        maximumValue = max(maximumValue, sampleValue);
    }
    historySignal = clamp(historySignal, minimumValue - 0.025, maximumValue + 0.025);

    float screenMotion = length(previousUv - uv);
    float motionConfidence = 1.0 - smoothstep(0.003, 0.10, screenMotion);
    float densityChange = abs(historySignal.g - currentSignal.g)
                        + abs(historySignal.r - currentSignal.r) * 0.55
                        + abs(historySignal.b - currentSignal.b) * 0.72;
    float evolutionConfidence = 1.0 - smoothstep(0.012, 0.085, densityChange);
    float responsiveHistory = mix(0.48, 1.0, evolutionConfidence);
    float historyWeight = PreviousCameraBlend.w * validDepth
                        * mix(0.60, 1.0, motionConfidence) * responsiveHistory;
    vec3 filtered = mix(currentSignal, historySignal, clamp(historyWeight, 0.0, 0.90));
    fragColor = vec4(filtered.rg, current.b, filtered.b);
}
