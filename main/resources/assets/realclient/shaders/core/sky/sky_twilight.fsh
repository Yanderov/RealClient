#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Сумерки» — фиолетово-синие тона, первые звёзды на горизонте.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 horizon = vec3(0.85, 0.45, 0.55);
    vec3 mid     = vec3(0.40, 0.25, 0.55);
    vec3 zenith  = vec3(0.05, 0.05, 0.20);
    vec3 base = mix(horizon, mid, smoothstep(0.0, 0.4, t));
    base = mix(base, zenith, smoothstep(0.4, 0.95, t));

    base += vec3(starsField(dir, 0.0025, 4.0)) * smoothstep(0.0, 0.6, dir.y);

    OutColor = vec4(base * Intensity, 1.0);
}
