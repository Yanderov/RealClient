#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Туманность» — глубокие фиолетово-розовые газовые облака.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec3 base = vec3(0.02, 0.01, 0.04);

    vec2 nuv = skyUV(dir) * 4.0 + Time * 0.015;
    float n1 = fbm(nuv);
    float n2 = fbm(nuv * 2.5 + 9.0);
    float density = clamp(n1 + n2 * 0.4 - 0.4, 0.0, 1.0);

    vec3 colA = vec3(0.95, 0.30, 0.65);
    vec3 colB = vec3(0.30, 0.20, 0.95);
    vec3 colC = vec3(0.95, 0.85, 0.55);
    vec3 nebula = mix(colA, colB, smoothstep(0.0, 0.6, n2));
    nebula = mix(nebula, colC, smoothstep(0.7, 1.0, n1));

    base += nebula * density * 1.6;
    base += vec3(starsField(dir, 0.005, 4.0));

    OutColor = vec4(base * Intensity, 1.0);
}
