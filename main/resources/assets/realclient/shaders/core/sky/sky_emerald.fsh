#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Изумруд» — насыщенно-зелёное небо в золотых искрах.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.10, 0.55, 0.30), vec3(0.02, 0.20, 0.12), t);

    vec2 uv = skyUV(dir) * 6.0 + Time * 0.02;
    float n = fbm(uv);
    base = mix(base, vec3(0.20, 0.85, 0.45), smoothstep(0.4, 0.85, n) * 0.7);

    float sparkle = smoothstep(0.92, 1.0, fbm(uv * 4.0 + Time * 0.1));
    base += vec3(1.0, 0.95, 0.50) * sparkle * 0.7;

    OutColor = vec4(base * Intensity, 1.0);
}
