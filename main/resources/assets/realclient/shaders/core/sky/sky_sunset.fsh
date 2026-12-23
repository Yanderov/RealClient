#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Закат» — оранжево-фиолетовая палитра с диском солнца над горизонтом.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 horizon = vec3(1.00, 0.55, 0.18);
    vec3 mid     = vec3(0.85, 0.30, 0.45);
    vec3 zenith  = vec3(0.20, 0.10, 0.40);
    vec3 base = mix(horizon, mid, smoothstep(0.0, 0.3, t));
    base = mix(base, zenith, smoothstep(0.3, 0.9, t));

    // Диск солнца чуть над горизонтом, медленно дышит.
    vec3 sunDir = normalize(vec3(sin(Time * 0.05), 0.06, cos(Time * 0.05)));
    float d = max(dot(dir, sunDir), 0.0);
    base += vec3(1.0, 0.7, 0.35) * pow(d, 220.0) * 6.0;
    base += vec3(1.0, 0.55, 0.20) * pow(d, 28.0) * 0.6;

    // Лёгкие облака.
    vec2 cuv = skyUV(dir) * 4.0 + vec2(Time * 0.03, 0.0);
    float clouds = fbm(cuv) - 0.4;
    clouds = clamp(clouds * 1.5, 0.0, 1.0) * smoothstep(0.0, 0.35, dir.y);
    base = mix(base, vec3(1.0, 0.78, 0.55), clouds * 0.7);

    OutColor = vec4(base * Intensity, 1.0);
}
