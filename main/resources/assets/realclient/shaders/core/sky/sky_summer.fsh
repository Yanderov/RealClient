#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Лето» — ясное голубое небо с белыми кучевыми облаками.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 horizon = vec3(0.85, 0.95, 1.00);
    vec3 zenith  = vec3(0.30, 0.55, 0.95);
    vec3 base = mix(horizon, zenith, smoothstep(0.05, 0.85, t));

    // Облака: только в верхней половине неба.
    vec2 cuv = skyUV(dir) * 4.0 + vec2(Time * 0.02, 0.0);
    float clouds = fbm(cuv) - 0.45;
    clouds = clamp(clouds * 1.6, 0.0, 1.0) * smoothstep(0.05, 0.4, dir.y);
    base = mix(base, vec3(1.0), clouds * 0.85);

    OutColor = vec4(base * Intensity, 1.0);
}
