#version 330

layout(std140) uniform ChamsOutline {
    vec4 ColorGlow;
    vec4 Params;
};

in vec3 v_ViewPos;
in vec4 v_Color;

out vec4 fragColor;

void main() {
    vec3 geoNormal = cross(dFdx(v_ViewPos), dFdy(v_ViewPos));
    float len = length(geoNormal);
    if (len < 1.0e-8) discard;
    vec3 normal = geoNormal / len;
    vec3 viewDir = normalize(-v_ViewPos);
    if (dot(normal, viewDir) < 0.0) normal = -normal;

    float ndv = clamp(dot(normal, viewDir), 0.0, 1.0);
    float fresnel = pow(1.0 - ndv, 2.0);
    float glow = Params.y;
    float alpha = clamp(mix(0.12, 1.0, fresnel) * (0.55 + 0.45 * glow) * Params.z, 0.0, 1.0);
    if (alpha < 0.003) discard;

    vec3 color = ColorGlow.rgb * (0.75 + glow * 0.55) + v_Color.rgb * 0.05;
    fragColor = vec4(color, alpha);
}
