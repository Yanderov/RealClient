#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Океан» — небо как поверхность воды с переливами и каустикой.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.05, 0.45, 0.65), vec3(0.02, 0.15, 0.40), t);

    vec2 uv = skyUV(dir) * 10.0 + vec2(Time * 0.1, Time * 0.05);
    float w1 = fbm(uv);
    float w2 = fbm(uv * 1.7 + 5.0 - Time * 0.07);
    float caust = pow(abs(w1 - w2), 1.8);
    base += vec3(0.4, 0.8, 1.0) * caust * 1.6;

    // Лёгкие блики
    float glints = smoothstep(0.85, 1.0, fbm(uv * 3.0 + Time * 0.2));
    base += vec3(1.0) * glints * 0.5;

    OutColor = vec4(base * Intensity, 1.0);
}
