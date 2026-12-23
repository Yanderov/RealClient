#version 150

in vec2 uv;
out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform sampler2D HeightSampler;

layout(std140) uniform FrostData {
    mat4 InvProjection;
    mat4 InvView;
    vec4 ScreenTime;
    vec4 HeightMap;
    vec4 FrostSettings;
};

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise2(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(cell), hash21(cell + vec2(1, 0)), f.x),
               mix(hash21(cell + vec2(0, 1)), hash21(cell + vec2(1, 1)), f.x), f.y);
}

vec3 viewPosition(vec2 coord, float depth) {
    vec4 clip = vec4(coord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 position = InvProjection * clip;
    return position.xyz / max(abs(position.w), 0.00001);
}

void main() {
    vec4 scene = texture(SceneSampler, uv);
    float depth = texture(DepthSampler, uv).r;
    if (depth >= 0.99998 || FrostSettings.y <= 0.001) {
        fragColor = scene;
        return;
    }

    vec3 position = viewPosition(uv, depth);
    vec3 normal = normalize(cross(dFdx(position), dFdy(position)));
    if (dot(normal, -position) < 0.0) normal = -normal;
    vec3 worldNormal = normalize(mat3(InvView) * normal);
    vec3 world = (InvView * vec4(position, 1.0)).xyz;
    vec2 mapUv = (world.xz - HeightMap.xy) / max(HeightMap.z, 1.0);
    bool mapped = all(greaterThanEqual(mapUv, vec2(0.0))) && all(lessThanEqual(mapUv, vec2(1.0)));

    float top = smoothstep(0.55, 0.94, worldNormal.y);
    float belowTop = 0.0;
    if (mapped) {
        float groundHeight = HeightMap.w + texture(HeightSampler, mapUv).r * FrostSettings.x;
        belowTop = groundHeight - world.y;
        top *= 1.0 - smoothstep(0.07, 0.20, abs(belowTop));
    }

    float drift = noise2(world.xz * 0.62 + vec2(7.3, 2.1));
    float powder = noise2(world.xz * 9.0 + vec2(3.7, 19.1));
    float edge = noise2(world.xz * 5.2 + vec2(13.1, 4.7));
    float edgeDetail = noise2(world.xz * 17.0);
    float lipDepth = 0.045 + 0.105 * edge + 0.035 * edgeDetail + 0.025 * drift;
    float lip = mapped
            ? (1.0 - smoothstep(lipDepth - 0.014, lipDepth + 0.020, belowTop))
                    * smoothstep(-0.035, 0.005, belowTop)
            : 0.0;
    lip *= 1.0 - smoothstep(0.25, 0.65, abs(worldNormal.y));
    float cover = max(top, lip);
    if (cover < 0.001) {
        fragColor = scene;
        return;
    }

    float lum = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
    float light = 0.64 + 0.35 * smoothstep(0.015, 0.70, lum);
    float detail = 1.0 - smoothstep(0.018, 0.09, max(length(dFdx(world)), length(dFdy(world))));
    float grain = (noise2(world.xz * 48.0) - 0.5) * 0.035 * detail;
    float softness = 0.94 + 0.045 * drift + 0.025 * powder + grain;
    vec3 frost = mix(vec3(0.79, 0.86, 0.94), vec3(0.98, 0.985, 1.0), light) * softness;
    frost *= mix(0.86, 1.0, top);
    float coverage = (1.0 - exp(-FrostSettings.y * 3.8)) * (0.94 + 0.06 * drift);
    vec3 color = mix(scene.rgb, frost, clamp(cover * coverage, 0.0, 1.0));
    vec3 halfVector = normalize(normalize(vec3(0.45, 0.75, -0.4)) + normalize(-position));
    float sparkle = pow(max(dot(normal, halfVector), 0.0), 44.0)
            * smoothstep(0.78, 0.91, noise2(world.xz * 31.0)) * detail;
    color += vec3(0.055, 0.065, 0.08) * sparkle * top * coverage;
    fragColor = vec4(color, scene.a);
}
