#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Гроза» — тёмные грозовые тучи и редкие вспышки молний.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.08, 0.08, 0.10), vec3(0.04, 0.04, 0.06), t);

    vec2 cuv = skyUV(dir) * 6.0 + vec2(Time * 0.06, 0.0);
    float c = fbm(cuv);
    float clouds = smoothstep(0.35, 0.85, c) * smoothstep(-0.05, 0.5, dir.y);
    vec3 cloudCol = mix(vec3(0.05, 0.05, 0.08), vec3(0.50, 0.50, 0.55), c);
    base = mix(base, cloudCol, clouds);

    // Молнии: вспышки на основе шума по времени.
    float strike = step(0.985, hash11(floor(Time * 1.5)));
    float flicker = strike * smoothstep(0.0, 0.2, fract(Time * 1.5)) *
                    (1.0 - smoothstep(0.2, 0.8, fract(Time * 1.5)));
    float boltMask = smoothstep(0.55, 0.85, fbm(cuv * 1.5 + 13.0));
    base += vec3(1.0, 1.0, 1.2) * flicker * boltMask * 1.6;

    OutColor = vec4(base * Intensity, 1.0);
}
