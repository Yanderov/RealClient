#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Сакура» — мягкое розовое небо и лепестки на ветру.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 horizon = vec3(1.00, 0.85, 0.90);
    vec3 zenith  = vec3(0.65, 0.55, 0.85);
    vec3 base = mix(horizon, zenith, t);

    // Облака
    vec2 cuv = skyUV(dir) * 4.0 + vec2(Time * 0.03, 0.0);
    float clouds = fbm(cuv) - 0.45;
    clouds = clamp(clouds * 1.4, 0.0, 1.0) * smoothstep(0.0, 0.45, dir.y);
    base = mix(base, vec3(1.0), clouds * 0.5);

    // Лепестки летят по диагонали.
    vec2 puv = skyUV(dir) * 60.0 + vec2(Time * 1.2, Time * 0.8);
    vec2 pi = floor(puv);
    vec2 pf = fract(puv) - 0.5;
    float h = hash12(pi);
    float petal = step(0.985, h) * smoothstep(0.4, 0.0, length(pf));
    base += vec3(1.0, 0.55, 0.75) * petal * 1.4;

    OutColor = vec4(base * Intensity, 1.0);
}
