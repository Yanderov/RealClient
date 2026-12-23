#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Вулкан» — пепельное небо в красно-чёрных тонах с искрами.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.40, 0.10, 0.05), vec3(0.05, 0.02, 0.02), t);

    vec2 uv = skyUV(dir) * 5.0 + vec2(Time * 0.04, Time * 0.05);
    float n = fbm(uv);
    base = mix(base, vec3(0.06, 0.04, 0.04), smoothstep(0.4, 0.85, n));

    // Светящиеся прожилки лавы среди пепла.
    float lava = smoothstep(0.55, 0.80, fbm(uv * 2.0 + 5.0));
    base += vec3(1.0, 0.45, 0.10) * lava * 0.9;

    // Искры
    float sparks = step(0.985, fbm(uv * 6.0 + Time));
    base += vec3(1.0, 0.85, 0.5) * sparks * 1.4;

    OutColor = vec4(base * Intensity, 1.0);
}
