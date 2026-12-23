#version 150

in vec2 uv;
out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform WetWorldData {
    mat4 InvProjection;
    mat4 InvView;
    mat4 Projection;
    vec4 ScreenTime;
    vec4 SurfaceData;
};

vec3 viewPosition(vec2 coord, float depth) {
    float clipDepth = ScreenTime.z > 0.5 ? depth : depth * 2.0 - 1.0;
    vec4 clip = vec4(coord * 2.0 - 1.0, clipDepth, 1.0);
    vec4 position = InvProjection * clip;
    return position.xyz / max(abs(position.w), 0.00001) * sign(position.w);
}

bool isSkyDepth(float depth) {
    return ScreenTime.z > 0.5 ? depth < 0.000001 : depth >= 0.999999;
}

float finiteDepth(float depth) {
    return isSkyDepth(depth) ? (ScreenTime.z > 0.5 ? 0.000001 : 0.999999) : depth;
}

bool projectPoint(vec3 point, out vec2 coord) {
    vec4 clip = Projection * vec4(point, 1.0);
    if (clip.w <= 0.0001) return false;
    coord = clip.xy / clip.w * 0.5 + 0.5;
    return all(greaterThanEqual(coord, vec2(0.002))) && all(lessThanEqual(coord, vec2(0.998)));
}

vec3 sampleReflection(vec2 hitUv, float radius) {
    vec2 texel = 1.0 / max(ScreenTime.xy, vec2(1.0));
    vec2 offset = texel * clamp(radius, 2.0, 18.0);
    vec3 color = texture(SceneSampler, hitUv).rgb * 0.28;
    for (int tap = 0; tap < 8; tap++) {
        float angle = 6.2831853 * (float(tap) / 8.0);
        vec2 direction = vec2(cos(angle), sin(angle));
        color += texture(SceneSampler, clamp(hitUv + direction * offset, vec2(0.001), vec2(0.999))).rgb * 0.09;
    }
    return color;
}

void main() {
    float depth = texture(DepthSampler, uv).r;
    if (isSkyDepth(depth)) {
        fragColor = vec4(0.0);
        return;
    }

    vec3 position = viewPosition(uv, depth);
    vec2 texel = 1.0 / max(ScreenTime.xy, vec2(1.0));
    vec2 leftUv = clamp(uv - vec2(texel.x, 0.0), vec2(0.001), vec2(0.999));
    vec2 rightUv = clamp(uv + vec2(texel.x, 0.0), vec2(0.001), vec2(0.999));
    vec2 downUv = clamp(uv - vec2(0.0, texel.y), vec2(0.001), vec2(0.999));
    vec2 upUv = clamp(uv + vec2(0.0, texel.y), vec2(0.001), vec2(0.999));
    vec3 leftPos = viewPosition(leftUv, finiteDepth(texture(DepthSampler, leftUv).r));
    vec3 rightPos = viewPosition(rightUv, finiteDepth(texture(DepthSampler, rightUv).r));
    vec3 downPos = viewPosition(downUv, finiteDepth(texture(DepthSampler, downUv).r));
    vec3 upPos = viewPosition(upUv, finiteDepth(texture(DepthSampler, upUv).r));
    vec3 dx = distance(leftPos, position) < distance(rightPos, position) ? position - leftPos : rightPos - position;
    vec3 dy = distance(downPos, position) < distance(upPos, position) ? position - downPos : upPos - position;
    vec3 normal = normalize(cross(dx, dy));
    if (dot(normal, -position) < 0.0) normal = -normal;
    vec3 worldNormal = normalize(mat3(InvView) * normal);
    float floorMask = smoothstep(0.82, 0.97, worldNormal.y);
    if (floorMask <= 0.001 || position.z >= -0.05) {
        fragColor = vec4(0.0);
        return;
    }

    vec3 viewDirection = normalize(-position);
    vec3 rayDirection = normalize(reflect(normalize(position), normal));
    if (dot(rayDirection, normal) <= 0.0) {
        fragColor = vec4(0.0);
        return;
    }

    float rain = clamp(SurfaceData.w, 0.0, 1.0);
    float roughness = clamp(SurfaceData.y + rain * SurfaceData.z * 0.10, 0.025, 0.82);
    vec3 rayOrigin = position + normal * 0.06 + rayDirection * 0.12;
    vec3 rayPoint = rayOrigin;
    vec2 hitUv = uv;
    bool hit = false;
    float previousDelta = -1.0;
    float previousTravel = 0.0;
    float travelled = 0.0;

    // Half-resolution trace keeps the depth march affordable while the final
    // composite is filtered back to the framebuffer's full resolution.
    // Every pixel starts its march at a slightly different distance (interleaved gradient noise); with equal
    // starts the steps lined up into visible stripes across the floor.
    float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    for (int stepIndex = 0; stepIndex < 64; stepIndex++) {
        float s = float(stepIndex) + 0.35 + jitter * 0.65;
        float nextTravel = 0.10 * s + 0.0036 * s * s;
        float stepLength = nextTravel - travelled;
        rayPoint = rayOrigin + rayDirection * nextTravel;
        travelled = nextTravel;
        if (travelled > 19.0 || rayPoint.z >= -0.05) break;

        vec2 sampleUv;
        if (!projectPoint(rayPoint, sampleUv)) break;
        float sceneDepth = texture(DepthSampler, sampleUv).r;
        if (isSkyDepth(sceneDepth)) {
            previousTravel = travelled;
            previousDelta = -1.0;
            continue;
        }
        vec3 scenePosition = viewPosition(sampleUv, sceneDepth);
        float delta = dot(rayPoint, rayPoint) - dot(scenePosition, scenePosition);
        if (delta > 0.0 && previousDelta < 0.0 && travelled > 0.25) {
            float low = previousTravel;
            float high = travelled;
            vec2 refinedUv = sampleUv;
            for (int refine = 0; refine < 5; refine++) {
                float middle = (low + high) * 0.5;
                vec3 refinePoint = rayOrigin + rayDirection * middle;
                vec2 refineUv;
                if (!projectPoint(refinePoint, refineUv)) {
                    low = middle;
                    continue;
                }
                float refineDepth = texture(DepthSampler, refineUv).r;
                if (isSkyDepth(refineDepth)) {
                    low = middle;
                    continue;
                }
                vec3 refineScene = viewPosition(refineUv, refineDepth);
                if (dot(refinePoint, refinePoint) > dot(refineScene, refineScene)) {
                    high = middle;
                    refinedUv = refineUv;
                } else {
                    low = middle;
                }
            }
            float refinedTravel = (low + high) * 0.5;
            vec3 refinedPoint = rayOrigin + rayDirection * refinedTravel;
            float refinedDepth = texture(DepthSampler, refinedUv).r;
            float error = abs(length(refinedPoint) - length(viewPosition(refinedUv, refinedDepth)));
            if (!isSkyDepth(refinedDepth) && error < 0.35 + refinedTravel * 0.06) {
                hitUv = refinedUv;
                travelled = refinedTravel;
                hit = true;
                break;
            }
        }
        previousDelta = delta;
        previousTravel = travelled;
    }

    bool environmentHit = false;
    vec3 environmentColor = vec3(0.0);
    if (!hit) {
        vec4 rayClip = Projection * vec4(rayDirection, 0.0);
        if (rayClip.w > 0.00001) {
            vec2 skyUv = rayClip.xy / rayClip.w * 0.5 + 0.5;
            if (all(greaterThan(skyUv, vec2(0.002))) && all(lessThan(skyUv, vec2(0.998)))
                    && isSkyDepth(texture(DepthSampler, skyUv).r)) {
                hitUv = skyUv;
                environmentColor = texture(SceneSampler, skyUv).rgb;
                environmentHit = true;
            }
        }
    }

    float f0 = SurfaceData.z > 0.5 ? 0.04 : 0.65;
    float cosine = max(dot(normal, viewDirection), 0.0);
    float fresnel = f0 + (1.0 - f0) * pow(1.0 - cosine, 5.0);
    float reflectance = SurfaceData.x * fresnel * (1.0 - roughness * 0.45);
    float edgeFade = (hit || environmentHit)
            ? smoothstep(0.0, 0.035, min(min(hitUv.x, hitUv.y), min(1.0 - hitUv.x, 1.0 - hitUv.y))) : 0.0;
    float distanceFade = environmentHit ? 0.70 : hit ? 1.0 - smoothstep(9.0, 19.0, travelled) : 0.0;
    float amount = clamp(reflectance, 0.0, 0.92) * floorMask * edgeFade * distanceFade;
    float blurRadius = roughness * roughness * travelled * 14.0;
    vec3 worldPosition = (InvView * vec4(position, 1.0)).xyz;
    float ripple = sin(worldPosition.x * 1.8 + ScreenTime.w * 2.0)
            * sin(worldPosition.z * 2.1 - ScreenTime.w * 1.6);
    hitUv += vec2(ripple, -ripple) * rain * SurfaceData.z * 0.0015;
    vec3 reflection = hit ? sampleReflection(hitUv, blurRadius) : environmentHit ? environmentColor : vec3(0.0);
    fragColor = vec4(reflection, amount);
}
