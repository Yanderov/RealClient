#version 330

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform MotionBlur {
    mat4 u_InvProj;
    mat4 u_InvView;
    mat4 u_PrevProj;
    mat4 u_PrevView;
    vec4 u_CamDelta;
    vec4 u_Temporal;
    vec4 u_Sample;
    vec4 u_Curve;
    vec4 u_Offset;
};

in vec2 TexCoord;

out vec4 fragColor;

vec3 reconstruct(vec2 uv) {
    float depth = texture(DepthSampler, uv).r;
    vec4 clip = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = u_InvProj * clip;
    vec3 viewPos = view.xyz / max(view.w, 1e-5);
    vec4 world = u_InvView * vec4(viewPos, 1.0);
    return world.xyz;
}

vec2 projectPrev(vec3 world, vec3 camDelta) {
    vec4 view = u_PrevView * vec4(world - camDelta, 1.0);
    vec4 clip = u_PrevProj * view;
    return clip.xy / max(clip.w, 1e-5) * 0.5 + 0.5;
}

void main() {
    vec2 uv = TexCoord;
    vec4 scene = texture(SceneSampler, uv);
    vec3 world = reconstruct(uv);
    vec2 prevUv = projectPrev(world, u_CamDelta.xyz);
    prevUv += u_Offset.xy / max(u_Offset.zw, vec2(1.0));

    float strength = clamp(u_CamDelta.w, 0.0, 1.0);
    float temporal = clamp(u_Temporal.x * 0.1, 0.0, 0.9);
    float maxRadius = u_Sample.x;
    float edgeFocus = u_Sample.y;
    float chromatic = u_Sample.z;
    float samplesF = max(u_Curve.w, 1.0);
    int samples = int(samplesF + 0.5);

    vec2 deltaUv = (prevUv - uv) * (0.6 + strength);
    deltaUv = clamp(deltaUv * u_Offset.zw, -maxRadius, maxRadius) / max(u_Offset.zw, vec2(1.0));

    vec3 acc = scene.rgb;
    float weight = 1.0;
    float depth0 = texture(DepthSampler, uv).r;

    for (int i = 1; i <= 24; i++) {
        if (i > samples) break;
        float t = float(i) / samplesF;
        vec2 suv = uv + deltaUv * t;
        vec4 sampleCol = texture(SceneSampler, clamp(suv, vec2(0.001), vec2(0.999)));
        float sd = texture(DepthSampler, clamp(suv, vec2(0.001), vec2(0.999))).r;
        float dw = 1.0 - clamp(abs(sd - depth0) * u_Sample.w * 50.0, 0.0, 1.0);
        float w = dw * (1.0 - t * 0.5) * edgeFocus;
        acc += sampleCol.rgb * w;
        weight += w;
    }

    vec3 blurred = acc / max(weight, 1e-5);
    vec2 dir = deltaUv * chromatic * 4.0;
    blurred.r = mix(blurred.r, texture(SceneSampler, clamp(uv + dir, vec2(0.001), vec2(0.999))).r, 0.35);
    blurred.b = mix(blurred.b, texture(SceneSampler, clamp(uv - dir, vec2(0.001), vec2(0.999))).b, 0.35);

    vec3 prevCol = texture(SceneSampler, clamp(prevUv, vec2(0.001), vec2(0.999))).rgb;
    vec3 result = mix(blurred, prevCol, temporal * strength * clamp(u_Curve.z * 8.0, 0.0, 1.0));
    result = mix(scene.rgb, result, clamp(strength, 0.0, 1.0) * clamp(u_Curve.y * 20.0, 0.15, 1.0));
    fragColor = vec4(result, 1.0);
}
