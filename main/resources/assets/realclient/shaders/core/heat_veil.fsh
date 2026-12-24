#version 330

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform SurfaceEffect {
    mat4 u_InvViewProj;
    vec4 u_Params;
    vec4 u_Resolution;
    vec4 u_Boxes[48];
};

in vec2 TexCoord;

out vec4 fragColor;

vec3 reconstruct(vec2 uv) {
    float depth = texture(DepthSampler, uv).r;
    vec4 clip = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 world = u_InvViewProj * clip;
    return world.xyz / max(world.w, 1e-5);
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

void main() {
    vec3 world = reconstruct(TexCoord);
    vec2 offset = vec2(0.0);
    float time = u_Params.x;
    float strength = u_Params.z;
    float speed = u_Params.w;
    int count = int(u_Params.y + 0.5);

    for (int i = 0; i < 24; i++) {
        if (i >= count) break;
        vec4 mn = u_Boxes[i * 2];
        vec4 mx = u_Boxes[i * 2 + 1];
        if (all(lessThanEqual(mn.xyz, world)) && all(lessThanEqual(world, mx.xyz))) {
            vec2 local = world.xz * 2.5 + vec2(0.0, -time * speed * 1.7);
            float h01 = clamp((world.y - mn.y) / max(mx.y - mn.y, 0.01), 0.0, 1.0);
            float fade = smoothstep(0.0, 0.25, h01) * (1.0 - smoothstep(0.6, 1.0, h01));
            float n1 = noise(local * 3.0 + time * speed);
            float n2 = noise(local * 7.0 - time * speed * 1.3);
            float amp = strength * 0.0035 * mn.w * fade;
            offset += vec2(n1 - 0.5, n2 - 0.5) * amp * 2.0;
        }
    }

    vec2 uv = clamp(TexCoord + offset, vec2(0.001), vec2(0.999));
    fragColor = vec4(texture(SceneSampler, uv).rgb, 1.0);
}
