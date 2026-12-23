#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Инферно» — небо в багровых сполохах.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.45, 0.04, 0.02), vec3(0.10, 0.02, 0.04), t);

    vec2 uv = skyUV(dir) * 5.0 + vec2(Time * 0.05, Time * 0.08);
    float n = fbm(uv);
    float sparks = smoothstep(0.55, 0.95, fbm(uv * 2.5 + 5.0));

    vec3 hot = vec3(1.0, 0.55, 0.10) * (n * 1.4);
    base += hot * smoothstep(0.0, 0.7, n);
    base += vec3(1.0, 0.85, 0.30) * sparks * 0.8;

    OutColor = vec4(base * Intensity, 1.0);
}
