#version 150

in vec2 uv;
out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform sampler2D VolumeSampler;

layout(std140) uniform FogCompositeData {
    mat4 InvProjection;
    mat4 InvView;
    vec4 FullResolutionFarDebug;
    vec4 VolumeResolutionType;
    vec4 FogTintMode;
    vec4 AtmosphereStyle;
    vec4 CelestialScreen;
};

vec3 reconstructRelative(vec2 coord, float depth) {
    vec4 clip = vec4(coord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = InvProjection * clip;
    view /= max(abs(view.w), 0.00001);
    return (InvView * vec4(view.xyz, 1.0)).xyz;
}

void main() {
    float rawDepth = texture(DepthSampler, uv).r;
    float farPlane = max(FullResolutionFarDebug.z, 1.0);
    float depthNorm = rawDepth >= 0.99998
            ? 1.0
            : clamp(length(reconstructRelative(uv, rawDepth)) / farPlane, 0.0, 1.0);

    if (FullResolutionFarDebug.w > 0.5) {
        float visibleDepth = pow(depthNorm, 0.42);
        fragColor = vec4(vec3(visibleDepth), 1.0);
        return;
    }

    vec2 texel = 1.0 / max(VolumeResolutionType.xy, vec2(1.0));
    vec3 accumulated = vec3(0.0);
    float weightSum = 0.0;
    const vec2 upscaleOffsets[9] = vec2[](
        vec2(0.0, 0.0), vec2(1.0, 0.0), vec2(-1.0, 0.0),
        vec2(0.0, 1.0), vec2(0.0, -1.0),
        vec2(1.0, 1.0), vec2(-1.0, 1.0),
        vec2(1.0, -1.0), vec2(-1.0, -1.0)
    );
    for (int sampleIndex = 0; sampleIndex < 9; ++sampleIndex) {
        vec2 sampleUv = clamp(uv + upscaleOffsets[sampleIndex] * texel, 0.001, 0.999);
        vec4 volume = texture(VolumeSampler, sampleUv);
        float spatialWeight = sampleIndex == 0 ? 1.0
                : (sampleIndex < 5 ? 0.64 : 0.40);
        float depthWeight = exp(-abs(volume.b - depthNorm) * 120.0);
        float weight = spatialWeight * depthWeight;
        accumulated += volume.rga * weight;
        weightSum += weight;
    }

    vec3 fog = weightSum > 0.0001
            ? accumulated / weightSum
            : texture(VolumeSampler, uv).rga;
    vec3 scene = texture(SceneSampler, uv).rgb;
    float alpha = clamp(fog.g, 0.0, 0.82);

    // In Sky mode the haze inherits the current vanilla/Custom Sky palette.
    // Sampling a wide strip is stable and keeps the volume monochrome in
    // luminance while matching dawn, dusk and custom nebula themes.
    vec3 sampledSky = (
            texture(SceneSampler, vec2(0.18, 0.94)).rgb
          + texture(SceneSampler, vec2(0.50, 0.96)).rgb
          + texture(SceneSampler, vec2(0.82, 0.94)).rgb
    ) / 3.0;
    float tintMode = FogTintMode.w;
    vec3 tint = tintMode < 0.5 ? sampledSky : FogTintMode.rgb;
    if (tintMode > 2.5) tint = vec3(0.64);

    float tintLuminance = max(dot(tint, vec3(0.2126, 0.7152, 0.0722)), 0.12);
    vec3 chroma = clamp(tint / tintLuminance, vec3(0.42), vec3(2.25));
    vec3 coloredFog = clamp(chroma * (fog.r + 0.025), 0.0, 1.0);
    float chromaStrength = tintMode > 2.5 ? 0.0 : 0.78;
    vec3 fogColor = mix(vec3(fog.r), coloredFog, chromaStrength);

    // Optional, deliberately subtle spectral separation. It never introduces
    // particles and is disabled in the reference preset.
    if (AtmosphereStyle.w > 0.5) {
        float spectrum = sin((uv.y + depthNorm * 0.16) * 18.84956);
        vec3 rainbow = 0.5 + 0.5 * cos(vec3(0.0, 2.094, 4.188) + spectrum * 1.35);
        fogColor = mix(fogColor, fogColor * (0.82 + rainbow * 0.36), 0.22);
    }

    // Depth-occluded radial scattering from the projected real sun/moon.
    // The samples march toward the celestial source; terrain removes energy
    // from the integral and therefore casts long, soft screen-space shafts.
    float shaft = 0.0;
    float sourceStrength = CelestialScreen.z;
    float rayTime = CelestialScreen.w;
    float sunGlow = 0.0;
    if (sourceStrength > 0.001 && AtmosphereStyle.x > 0.001) {
        vec2 source = CelestialScreen.xy;
        vec2 towardSource = source - uv;
        float radialDistance = length(towardSource);
        vec2 sampleStep = towardSource / 8.0;
        vec2 sampleUv = uv;
        float illuminationDecay = 1.0;
        float visibilityIntegral = 0.0;
        float visibilityWeight = 0.0;
        float transmissionMinimum = 1.0;
        vec2 lateral = normalize(vec2(-towardSource.y, towardSource.x) + vec2(0.00001))
                     / max(FullResolutionFarDebug.xy, vec2(1.0));
        for (int sampleIndex = 0; sampleIndex < 8; ++sampleIndex) {
            sampleUv += sampleStep;
            float progress = float(sampleIndex + 1) / 8.0;
            float lane = float((sampleIndex % 3) - 1);
            float laneWidth = mix(2.5, 10.0, progress);
            vec2 safeUv = clamp(sampleUv + lateral * lane * laneWidth, 0.001, 0.999);
            float sampleDepth = texture(DepthSampler, safeUv).r;
            float openSky = smoothstep(0.994, 0.99998, sampleDepth);
            // Fog banks are smooth temporal volumes, so they supply the soft
            // penumbra which a binary depth buffer cannot represent alone.
            float volumeOcclusion = texture(VolumeSampler, safeUv).g;
            float mediumTransmission = exp(-volumeOcclusion * mix(2.2, 4.8, progress));
            float sampleTransmission = openSky * mediumTransmission;
            transmissionMinimum = min(transmissionMinimum, sampleTransmission);
            visibilityIntegral += sampleTransmission * illuminationDecay;
            visibilityWeight += illuminationDecay;
            illuminationDecay *= 0.94;
        }
        float visibility = visibilityIntegral / max(visibilityWeight, 0.001);
        float angle = atan(uv.y - source.y, uv.x - source.x);
        float slowBreathing = 0.88
                            + 0.08 * sin(rayTime * 0.055 + angle * 2.0)
                            + 0.04 * sin(rayTime * 0.031 - angle * 3.0);
        float visibilityFeather = max(fwidth(visibility) * 2.5, 0.028);
        float softTransmission = smoothstep(0.10 - visibilityFeather,
                                            0.82 + visibilityFeather,
                                            visibility);
        float penumbraContrast = smoothstep(0.02, 0.52, visibility - transmissionMinimum);
        float broadBeam = softTransmission * (0.70 + penumbraContrast * 0.38) * slowBreathing;
        float radialFalloff = exp(-radialDistance * 1.18);
        float distantReceiver = smoothstep(0.012, 0.13, depthNorm);
        float rayGain = AtmosphereStyle.x * (0.72 + AtmosphereStyle.x * 1.82);
        float volumeReceiver = 0.20 + alpha * 0.64;
        shaft = clamp(rayGain * sourceStrength * broadBeam * radialFalloff
              * distantReceiver * volumeReceiver, 0.0, 0.30);
        sunGlow = AtmosphereStyle.x * sourceStrength
                * exp(-radialDistance * 15.0) * (0.010 + visibility * 0.026);
    }

    vec3 composite = mix(scene, fogColor, alpha);
    float fogBrightness = max(fogColor.r, max(fogColor.g, fogColor.b));
    vec3 silverRayColor = mix(fogColor, vec3(max(fogBrightness, 0.62)), 0.34);
    // Screen blend is bounded, keeping the source bright without repeating
    // the old full-screen white overexposure.
    float worldShaftEnergy = clamp(fog.b, 0.0, 0.58);
    vec3 scatteredLight = silverRayColor * (shaft + sunGlow + worldShaftEnergy);
    composite = 1.0 - (1.0 - composite) * (1.0 - clamp(scatteredLight, 0.0, 0.34));
    fragColor = vec4(composite, 1.0);
}
