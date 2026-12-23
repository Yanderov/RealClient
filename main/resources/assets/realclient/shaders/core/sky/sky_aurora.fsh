#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Сияние» — северное сияние, переливы зелёного и фиолетового.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.02, 0.04, 0.10), vec3(0.01, 0.02, 0.06), t);

    // Звёзды — холодные, редкие.
    base += vec3(starsField(dir, 0.0025, 4.5));

    // Полосы сияния, движутся по горизонту.
    vec2 auv = skyUV(dir) * vec2(3.0, 6.0) + vec2(Time * 0.05, 0.0);
    float band = fbm(auv + vec2(0.0, sin(Time * 0.2 + auv.x * 4.0) * 0.3));
    float curtain = smoothstep(0.4, 0.95, band) * smoothstep(-0.05, 0.6, dir.y);

    vec3 colA = vec3(0.10, 1.00, 0.55);
    vec3 colB = vec3(0.55, 0.10, 0.95);
    float mixT = 0.5 + 0.5 * sin(Time * 0.3 + auv.x * 3.0);
    vec3 aurora = mix(colA, colB, mixT);

    base += aurora * curtain * 1.4;

    OutColor = vec4(base * Intensity, 1.0);
}
