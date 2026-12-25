#version 330
#define DIMASIK_DEPTH_TO_CLIP(value) ((value) * 2.0 - 1.0)

struct HeatVolume { vec4 MinPower; vec4 MaxUnused; };
layout(std140) uniform SurfaceEffect {
    mat4 InvViewProj;
    vec4 TimeCountStrengthSpeed;
    vec4 Screen;
    HeatVolume Volumes[24];
};
uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
in vec2 TexCoord;
out vec4 fragColor;

vec3 positionAt(vec2 uv, float depth) {
    vec4 p = InvViewProj * vec4(uv * 2.0 - 1.0, DIMASIK_DEPTH_TO_CLIP(depth), 1.0);
    return p.xyz / p.w;
}

void main() {
    vec4 scene = texture(SceneSampler, TexCoord);
    float depth = texture(DepthSampler, TexCoord).r;
    // A finite point also defines the camera ray when looking at the sky (far depth is zero).
    vec3 farPoint = positionAt(TexCoord, max(depth, 0.0001));
    vec3 ray = normalize(farPoint);
    float sceneDistance = depth > 0.0 ? length(farPoint) : 10000.0;
    vec3 safeRay = mix(vec3(0.000001), ray, greaterThan(abs(ray), vec3(0.000001)));
    vec3 invRay = 1.0 / safeRay;
    vec2 displacement = vec2(0.0);
    float firstHeat = 10000.0;
    float time = TimeCountStrengthSpeed.x * TimeCountStrengthSpeed.w;
    for (int i = 0; i < 24; i++) {
        if (i >= int(TimeCountStrengthSpeed.y)) break;
        vec3 lo = Volumes[i].MinPower.xyz, hi = Volumes[i].MaxUnused.xyz;
        vec3 a = lo * invRay, b = hi * invRay;
        vec3 nearAxis = min(a, b), farAxis = max(a, b);
        float entry = max(0.0, max(nearAxis.x, max(nearAxis.y, nearAxis.z)));
        float end = min(sceneDistance - 0.025, min(farAxis.x, min(farAxis.y, farAxis.z)));
        if (end <= entry) continue;
        vec3 p = ray * mix(entry, end, 0.5);
        vec3 local = (p - lo) / max(hi - lo, vec3(0.01));
        float side = smoothstep(0.0, 0.16, local.x) * smoothstep(0.0, 0.16, 1.0 - local.x)
                   * smoothstep(0.0, 0.16, local.z) * smoothstep(0.0, 0.16, 1.0 - local.z);
        float rise = smoothstep(0.0, 0.10, local.y) * (1.0 - smoothstep(0.3, 1.0, local.y));
        float weight = side * rise * min(end - entry, 1.5) * Volumes[i].MinPower.w;
        if (weight < 0.001) continue;
        // Coordinates are relative to the source, so the turbulence stays attached while the camera moves.
        vec3 q = p - lo;
        vec2 turbulence = vec2(sin(q.y * 10.0 - time * 3.1 + sin(q.z * 7.0 + time)),
                               cos(q.x * 9.0 + q.y * 6.0 - time * 2.4));
        displacement += turbulence * weight;
        firstHeat = min(firstHeat, entry);
    }
    if (firstHeat >= 9999.0) { fragColor = scene; return; }
    vec2 offset = displacement / max(1.0, length(displacement)) * TimeCountStrengthSpeed.z / Screen.xy;
    vec2 shifted = clamp(TexCoord + offset, 0.5 / Screen.xy, 1.0 - 0.5 / Screen.xy);
    float shiftedDepth = texture(DepthSampler, shifted).r;
    // Never pull a foreground silhouette into a heat volume behind it.
    float shiftedDistance = shiftedDepth > 0.0 ? length(positionAt(shifted, shiftedDepth)) : 10000.0;
    if (shiftedDistance < firstHeat + 0.03) { fragColor = scene; return; }
    fragColor = vec4(texture(SceneSampler, shifted).rgb, scene.a);
}
