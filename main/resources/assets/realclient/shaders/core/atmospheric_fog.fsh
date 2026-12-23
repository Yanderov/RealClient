#version 150

in vec2 uv;
out vec4 fragColor;

uniform sampler2D DepthSampler;
uniform sampler2D EnvironmentSampler;

layout(std140) uniform FogVolumeData {
    mat4 InvProjection;
    mat4 InvView;
    vec4 ResolutionTimePhase;
    vec4 CameraPositionNear;
    vec4 FogRangeDensityType;
    vec4 CloudCoverageWindLight;
    vec4 LayerWeightsQuality;
    vec4 LayerGeometry0;
    vec4 LayerGeometry1;
    vec4 Weather0;
    vec4 Weather1;
    vec4 VortexPositionRadius;
    vec4 Weather2;
    vec4 Environment0;
    vec4 Environment1;
    vec4 AtmosphereStyle;
    vec4 AtmosphereLight;
    vec4 AtmosphereMotion;
};

#define Resolution ResolutionTimePhase.xy
#define Time ResolutionTimePhase.z
#define FramePhase ResolutionTimePhase.w
#define CameraPosition CameraPositionNear.xyz
#define FogStart FogRangeDensityType.x
#define FogEnd FogRangeDensityType.y
#define Density FogRangeDensityType.z
#define FogType FogRangeDensityType.w
#define CloudScale CloudCoverageWindLight.x
#define Coverage CloudCoverageWindLight.y
#define WindStrength CloudCoverageWindLight.z
#define SkyLuminance CloudCoverageWindLight.w
#define GroundWeight LayerWeightsQuality.x
#define MiddleWeight LayerWeightsQuality.y
#define UpperWeight LayerWeightsQuality.z
#define Quality LayerWeightsQuality.w
#define GroundThickness LayerGeometry0.x
#define MiddleHeight LayerGeometry0.y
#define MiddleThickness LayerGeometry0.z
#define UpperHeight LayerGeometry0.w
#define UpperThickness LayerGeometry1.x
#define Scattering LayerGeometry1.y
#define FarPlane LayerGeometry1.z
#define IndoorFactor LayerGeometry1.w
#define WindVector Weather0.xy
#define FrontStrength Weather0.z
#define WaveStrength Weather0.w
#define CalmStrength Weather1.x
#define VortexStrength Weather1.y
#define HurricaneStrength Weather1.z
#define EventStrength Weather1.w
#define VortexPosition VortexPositionRadius.xyz
#define VortexRadius VortexPositionRadius.w
#define VortexSpin Weather2.x
#define Immersion Weather2.y
#define Activity Weather2.z
#define EnvironmentOrigin Environment0.xy
#define EnvironmentSpan Environment0.z
#define EnvironmentBottom Environment0.w
#define EnvironmentHeight Environment1.x
#define ScatteringHeight AtmosphereStyle.x
#define LightRays AtmosphereStyle.y
#define Softness AtmosphereStyle.z
#define Rainbow AtmosphereStyle.w
#define CelestialDirection AtmosphereLight.xyz
#define IntegratedFlow AtmosphereMotion.xyz

float hash31(vec3 p) {
    p = fract(p * vec3(443.897, 441.423, 437.195));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float noise3(vec3 x) {
    vec3 cell = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hash31(cell), hash31(cell + vec3(1, 0, 0)), f.x),
            mix(hash31(cell + vec3(0, 1, 0)), hash31(cell + vec3(1, 1, 0)), f.x), f.y),
        mix(mix(hash31(cell + vec3(0, 0, 1)), hash31(cell + vec3(1, 0, 1)), f.x),
            mix(hash31(cell + vec3(0, 1, 1)), hash31(cell + vec3(1, 1, 1)), f.x), f.y),
        f.z
    );
}

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise2(vec2 x) {
    vec2 cell = floor(x);
    vec2 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(cell), hash21(cell + vec2(1.0, 0.0)), f.x),
        mix(hash21(cell + vec2(0.0, 1.0)), hash21(cell + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

vec3 reconstructRelative(vec2 coord, float depth) {
    vec4 clip = vec4(coord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = InvProjection * clip;
    view /= max(abs(view.w), 0.00001);
    return (InvView * vec4(view.xyz, 1.0)).xyz;
}

float interleavedGradientNoise(vec2 pixel, float phase) {
    vec2 shifted = pixel + vec2(47.0, 17.0) * phase;
    return fract(52.9829189 * fract(dot(shifted, vec2(0.06711056, 0.00583715))));
}

vec3 environmentAt(vec3 worldPosition) {
    vec2 mapUv = (worldPosition.xz - EnvironmentOrigin) / max(EnvironmentSpan, 1.0);
    float inside = step(0.0, mapUv.x) * step(0.0, mapUv.y)
                 * step(mapUv.x, 1.0) * step(mapUv.y, 1.0);
    vec3 data = texture(EnvironmentSampler, clamp(mapUv, 0.002, 0.998)).rgb;
    float ground = EnvironmentBottom + data.r * EnvironmentHeight;
    // The local atlas dominates while it is available; the camera-wide value
    // is only a smooth fallback outside the atlas and during rebuilds.
    float exposure = mix(IndoorFactor, data.b, inside * 0.78);
    float canopy = data.g * 16.0;
    return vec3(ground, exposure, canopy);
}

float layerMask(vec3 worldPosition, vec3 environment) {
    float aboveGround = worldPosition.y - environment.x;
    float ground = exp(-max(aboveGround, 0.0) / max(GroundThickness, 1.0));
    ground *= smoothstep(-2.5, 1.0, aboveGround) * GroundWeight;

    float middleCenter = environment.x + MiddleHeight;
    float middle = exp(-pow(abs(worldPosition.y - middleCenter)
                           / max(MiddleThickness * 0.5, 1.0), 2.0)) * MiddleWeight;

    float upperCenter = environment.x + UpperHeight;
    float upper = exp(-pow(abs(worldPosition.y - upperCenter)
                          / max(UpperThickness * 0.5, 1.0), 2.0)) * UpperWeight;

    float enclosure = mix(0.14, 1.0, clamp(environment.y, 0.0, 1.0));
    return (ground + middle + upper) * enclosure;
}

float weatherDensity(vec3 relativePosition, vec3 worldPosition) {
    vec2 windDirection = normalize(WindVector + vec2(0.001));
    float windResponse = 0.34 + clamp(WindStrength, 0.0, 2.0) * 0.88;
    float windProjection = dot(worldPosition.xz
                         - IntegratedFlow.xz * windResponse, windDirection);
    float front = 0.5 + 0.5 * sin(windProjection * 0.035);
    front = smoothstep(0.34, 0.82, front) * FrontStrength;
    float wave = 0.5 + 0.5 * sin(length(relativePosition.xz) * 0.055
                                 - Time * (0.16 + Activity * 0.09)
                                 + relativePosition.y * 0.025);
    wave = smoothstep(0.24, 0.90, wave) * WaveStrength;
    return 1.0 + front * 0.75 + wave * 0.62 - CalmStrength * 0.32;
}

float vortexDensity(vec3 relativePosition) {
    if (VortexStrength + HurricaneStrength < 0.001) return 0.0;
    vec3 local = relativePosition - VortexPosition;
    float radius = length(local.xz);
    float safeRadius = max(VortexRadius, 4.0);
    float shell = smoothstep(1.8, safeRadius * 0.30, radius)
                * (1.0 - smoothstep(safeRadius * 0.70, safeRadius, radius));
    float vertical = smoothstep(-8.0, 1.0, local.y)
                   * (1.0 - smoothstep(safeRadius * 0.45, safeRadius * 1.35, local.y));
    float angle = atan(local.z, local.x);
    float spiral = 0.5 + 0.5 * sin(angle * 5.0 - radius * 0.52
                                  - VortexSpin * 2.4 + local.y * 0.18);
    float strength = VortexStrength * 0.62 + HurricaneStrength;
    return shell * vertical * (0.28 + smoothstep(0.38, 0.82, spiral)) * strength;
}

float henyeyGreenstein(float cosine, float g) {
    float g2 = g * g;
    return (1.0 - g2) / max(pow(1.0 + g2 - 2.0 * g * cosine, 1.5), 0.001);
}

// Project the sample toward the celestial light onto a virtual moisture deck.
// Every point on the same light line reaches the same footprint, so openings
// in this moving deck produce genuine world-space light columns with parallax.
float cloudDeckTransmission(vec3 worldPosition, vec3 lightDirection, vec3 windOffset) {
    float lightY = max(lightDirection.y, 0.10);
    float deckHeight = max(
        ScatteringHeight,
        CameraPosition.y + max(UpperHeight, 48.0) + UpperThickness * 0.35
    );
    float distanceToDeck = max((deckHeight - worldPosition.y) / lightY, 0.0);
    vec2 footprint = worldPosition.xz + lightDirection.xz * distanceToDeck;
    footprint = mod(footprint - windOffset.xz * 0.72, 8192.0);

    vec2 deckUv = footprint * (0.0105 / max(CloudScale, 0.30));
    float broadCloud = noise2(deckUv + vec2(11.7, -8.3));
    float brokenCloud = 0.5 + 0.5 * sin(dot(deckUv, vec2(2.17, -1.43))
                                      + broadCloud * 4.8);
    float cloudField = broadCloud * 0.80 + brokenCloud * 0.20;
    float threshold = mix(0.76, 0.38, clamp(Coverage, 0.0, 1.0));
    float cloudOpacity = smoothstep(threshold - 0.13, threshold + 0.17, cloudField);
    return exp(-cloudOpacity * mix(1.30, 3.10, clamp(Coverage, 0.0, 1.0)));
}

void main() {
    float rawDepth = texture(DepthSampler, uv).r;
    bool skyPixel = rawDepth >= 0.99998;
    if (FogType > 1.5 && !skyPixel) {
        fragColor = vec4(0.0, 0.0, clamp(length(reconstructRelative(uv, rawDepth)) / FarPlane, 0.0, 1.0), 0.0);
        return;
    }

    vec3 surfaceRelative = reconstructRelative(uv, skyPixel ? 0.99999 : rawDepth);
    vec3 ray = normalize(surfaceRelative);
    float sceneDistance = skyPixel ? FogEnd : min(length(surfaceRelative), FogEnd);
    float endDistance = min(sceneDistance, FogEnd);
    // Sky must use the same sentinel as the full-resolution depth buffer.
    // FogEnd/FarPlane made every bilateral weight on the sky nearly zero,
    // exposing the raw low-resolution pixels as torn bands.
    float sceneDepthSignal = skyPixel
            ? 1.0
            : clamp(sceneDistance / FarPlane, 0.0, 1.0);
    if (endDistance <= FogStart + 0.01) {
        fragColor = vec4(0.0, 0.0, sceneDepthSignal, 0.0);
        return;
    }

    int steps = Quality < 1.5 ? 8 : (Quality < 2.5 ? 12 : 16);
    float raySpan = endDistance - FogStart;
    float spatialJitter = interleavedGradientNoise(gl_FragCoord.xy, 0.0);
    float temporalJitter = fract(FramePhase * 0.61803398875) - 0.5;
    // Keep the pattern mostly stationary; temporal supersampling moves only
    // a small fraction of an interval instead of replacing the whole ray.
    float jitter = clamp(mix(0.5, spatialJitter, 0.72)
                       + temporalJitter * 0.08, 0.08, 0.92);
    float transmittance = 1.0;
    float accumulatedLight = 0.0;
    float accumulatedAlpha = 0.0;
    float accumulatedShaftEnergy = 0.0;
    float previousOpticalDensity = -1.0;
    float effectiveDensity = 0.060 + pow(clamp(Density, 0.0, 1.0), 0.86) * 0.60;
    float scale = max(CloudScale, 0.18);
    vec3 stableCamera = mod(CameraPosition, 4096.0);
    vec2 windDirection = normalize(WindVector + vec2(0.001));
    // Even a low user setting retains a slow physical air current; the slider
    // controls strength instead of accidentally stopping the whole medium.
    float windResponse = 0.34 + clamp(WindStrength, 0.0, 2.0) * 0.88;
    vec3 windOffset = IntegratedFlow * windResponse;

    vec3 lightDirection = normalize(CelestialDirection + vec3(0.00001));
    float anisotropy = mix(0.24, 0.68, Scattering);
    float phase = henyeyGreenstein(dot(ray, lightDirection), anisotropy);
    float phasePeak = henyeyGreenstein(1.0, anisotropy);
    float forwardScatter = clamp(phase / max(phasePeak, 0.001), 0.0, 1.0);

    for (int index = 0; index < 16; ++index) {
        if (index >= steps) break;
        // Power-distributed intervals spend most samples in the first 64
        // blocks.  A 320-block fog range therefore no longer skips the volume
        // around the player or collapses into a distant screen-space wall.
        float intervalStart = pow(float(index) / float(steps), 1.82);
        float intervalEnd = pow(float(index + 1) / float(steps), 1.82);
        // Decorrelating adjacent intervals prevents their integration error
        // from lining up into camera-centred spokes.
        float stepJitter = fract(jitter + float(index) * 0.61803398875);
        float intervalSample = mix(intervalStart, intervalEnd, 0.32 + stepJitter * 0.36);
        float distanceAlongRay = FogStart + intervalSample * raySpan;
        float stepLength = max((intervalEnd - intervalStart) * raySpan, 0.05);
        vec3 relativePosition = ray * distanceAlongRay;
        vec3 worldPosition = CameraPosition + relativePosition;
        vec3 environment = environmentAt(worldPosition);

        // World-space semi-Lagrangian advection: structures move in blocks
        // per second.  Two decorrelated warps create rolling curls rather
        // than sliding a static 2-D noise texture over the screen.
        float relativeLayerHeight = clamp(
            (worldPosition.y - environment.x)
            / max(UpperHeight + UpperThickness, 32.0), 0.0, 1.0
        );
        float shearFactor = mix(0.58, 1.48, smoothstep(0.0, 1.0, relativeLayerHeight));
        float evolution = dot(IntegratedFlow, vec3(0.019, 0.031, -0.017));
        vec2 crossWind = vec2(-windDirection.y, windDirection.x)
                       * sin(relativeLayerHeight * 5.4 + evolution * 0.42)
                       * (0.7 + Activity * 0.55);
        vec3 heightWind = windOffset * shearFactor;
        heightWind.xz += crossWind;
        vec3 advectedWorld = stableCamera + relativePosition - heightWind;
        vec3 p = advectedWorld * (0.0175 / scale);
        p.y *= 0.52;
        // Cheap curl-like evolution prevents the volume from behaving as one
        // rigid texture translated by the wind. It bends and rolls as air
        // displacement accumulates, without adding another expensive noise.
        float curlAmount = 0.055 + clamp(Activity, 0.0, 2.0) * 0.050;
        p += vec3(
            sin(p.z * 0.71 + evolution),
            cos(p.x * 0.53 - evolution * 0.73),
            sin((p.x - p.y) * 0.47 + evolution * 0.61)
        ) * curlAmount;
        float macro = noise3(p * 0.46 + vec3(1.7, 4.1, -2.3));
        float warpA = noise3(p * 0.73 + vec3(7.3, -3.1, 5.9));
        vec3 warped = p + vec3(warpA - 0.5, (macro - 0.5) * 0.48,
                               (warpA - macro) * 0.72) * 1.15;
        float body = noise3(warped);
        float detail = noise3(warped * 2.13 + vec3(5.2, 1.9, -7.4));
        float field = macro * 0.27 + body * 0.55 + detail * 0.18;
        // Close pixels represent a small world-space footprint. Fade only the
        // highest octave there so nearby fog stays smooth and volumetric.
        float nearContinuity = 1.0 - smoothstep(18.0, 62.0, distanceAlongRay);
        float broadField = macro * 0.62 + body * 0.38;
        field = mix(field, broadField, nearContinuity * 0.64);

        float threshold = mix(0.72, 0.38, clamp(Coverage, 0.0, 1.0));
        float physicalSoftness = 0.28 + clamp(Softness, 0.0, 1.0) * 0.72;
        float bankSoftness = mix(0.18, 0.38, physicalSoftness);
        float bank = smoothstep(threshold - bankSoftness,
                                threshold + bankSoftness, field);

        // Moist air is a world-space medium. Distance changes optical depth,
        // never the underlying density, so near wisps and distant haze belong
        // to the same continuous volume.
        float heightFeather = mix(10.0, 48.0, physicalSoftness);
        float belowScatteringCeiling = 1.0 - smoothstep(
                ScatteringHeight - heightFeather,
                ScatteringHeight + heightFeather,
                worldPosition.y
        );
        float layers = layerMask(worldPosition, environment);
        float verticalHumidity = mix(0.20, 1.0, belowScatteringCeiling);
        float layerHumidity = 0.30 + clamp(layers, 0.0, 1.8) * 0.70;
        float bankBody = mix(0.07, 1.08, bank);
        bankBody = mix(bankBody, 0.28 + bank * 0.78, Softness * 0.42);
        float dynamicWeather = weatherDensity(relativePosition, worldPosition);
        float vortex = vortexDensity(relativePosition);
        float nearImmersion = Immersion * (1.0 - smoothstep(4.0, 36.0, distanceAlongRay));
        float environmentalExposure = mix(0.10, 1.0, clamp(environment.y, 0.0, 1.0));
        float weatherModulation = mix(1.0, dynamicWeather, 0.20 + Activity * 0.12);
        float ribbonPhase = worldPosition.y * 0.082 + body * 4.5
                          + dot(advectedWorld.xz, windDirection) * 0.021;
        float livingRibbon = 0.78 + 0.34 * smoothstep(-0.52, 0.66, sin(ribbonPhase));
        float nearWispNoise = smoothstep(0.57, 0.82, detail * 0.72 + macro * 0.28);
        float nearWisp = nearWispNoise
                       * (1.0 - smoothstep(72.0, 150.0, distanceAlongRay))
                       * (0.23 + GroundWeight * 0.20);
        float localParallax = (1.0 - smoothstep(18.0, 74.0, distanceAlongRay))
                            * smoothstep(0.42, 0.78, body * 0.62 + detail * 0.38)
                            * (0.12 + Activity * 0.06);
        float cameraBubble = smoothstep(FogStart, FogStart + 7.0, distanceAlongRay);
        float localField = (verticalHumidity * layerHumidity * bankBody
                         * environmentalExposure * weatherModulation * livingRibbon
                         + nearWisp + localParallax + vortex * 0.42 + nearImmersion) * cameraBubble;
        localField = max(0.0, localField);

        float opticalDensity = localField * effectiveDensity;
        // Trapezoidal integration joins neighbouring ray intervals instead of
        // rendering each sparse step as an isolated slab.
        float integratedDensity = previousOpticalDensity < 0.0
                ? opticalDensity
                : mix(previousOpticalDensity, opticalDensity, 0.5);
        previousOpticalDensity = opticalDensity;
        float extinction = integratedDensity * stepLength * 0.023;
        float alpha = 1.0 - exp(-extinction);
        float silverEdge = smoothstep(0.22, 0.62, field) * (1.0 - smoothstep(0.62, 0.92, field));
        float selfShadow = exp(-max(macro - body, 0.0) * (1.7 + Scattering * 0.9));
        float deckTransmission = cloudDeckTransmission(
            worldPosition, lightDirection, windOffset * 1.32
        );
        float shaftCore = pow(deckTransmission, 0.72);
        float shaftEdge = smoothstep(0.10, 0.48, deckTransmission)
                        * (1.0 - smoothstep(0.58, 0.94, deckTransmission));
        float elevationStrength = smoothstep(0.035, 0.34, lightDirection.y);
        float atmosphericBase = 0.47 + SkyLuminance * 0.40;
        float directScatter = LightRays * SkyLuminance
                            * (0.24 + forwardScatter * 0.76)
                            * selfShadow * elevationStrength
                            * (0.10 + shaftCore * 0.90);
        float lighting = atmosphericBase
                       + silverEdge * (0.06 + Scattering * 0.11)
                       + directScatter * (0.58 + silverEdge * 0.52 + shaftEdge * 0.46);
        lighting = clamp(lighting, 0.38, 1.12);

        accumulatedLight += transmittance * alpha * lighting;
        accumulatedAlpha += transmittance * alpha;
        // Store single-scattering energy independently from fog opacity.
        // Composite applies it once, avoiding the former alpha-squared loss
        // which made physically thin shafts almost invisible.
        float shaftEnergy = directScatter
                          * (0.48 + shaftCore * 0.34 + shaftEdge * 0.44);
        accumulatedShaftEnergy += transmittance * alpha * shaftEnergy;
        transmittance *= 1.0 - alpha;
        if (transmittance < 0.035) break;
    }

    float nearFade = smoothstep(FogStart,
                                FogStart + 8.0,
                                sceneDistance);
    float structuredAlpha = clamp(accumulatedAlpha * nearFade, 0.0, skyPixel ? 0.88 : 0.80);
    // A very weak continuous moisture floor only fills gaps left between 16
    // ray intervals. It is too small to flatten the visible moving banks.
    float continuousSpan = max(sceneDistance - FogStart, 0.0);
    float baseHaze = 1.0 - exp(-continuousSpan * effectiveDensity * 0.00090);
    baseHaze *= mix(0.16, 0.58, clamp(IndoorFactor, 0.0, 1.0));
    baseHaze *= mix(0.42, 0.66, clamp(Coverage, 0.0, 1.0)) * nearFade;
    float alpha = 1.0 - (1.0 - structuredAlpha) * (1.0 - baseHaze);
    alpha = clamp(alpha, 0.0, skyPixel ? 0.88 : 0.80);
    float gray = accumulatedAlpha > 0.0001
            ? clamp(accumulatedLight / accumulatedAlpha, 0.38, 1.12)
            : 0.50;
    float shaftEnergy = clamp(accumulatedShaftEnergy * nearFade * 2.35, 0.0, 0.58);
    float baseGray = clamp(0.46 + SkyLuminance * 0.24, 0.42, 0.78);
    gray = mix(gray, baseGray, clamp(baseHaze / max(alpha, 0.001), 0.0, 0.28));
    fragColor = vec4(gray, alpha, sceneDepthSignal, shaftEnergy);
}
