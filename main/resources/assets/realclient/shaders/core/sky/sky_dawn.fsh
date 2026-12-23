#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Рассвет» — мягкий розовый горизонт переходит в утреннюю синь.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 horizon = vec3(1.00, 0.78, 0.65);
    vec3 mid     = vec3(0.95, 0.55, 0.55);
    vec3 zenith  = vec3(0.35, 0.55, 0.90);
    vec3 base = mix(horizon, mid, smoothstep(0.05, 0.35, t));
    base = mix(base, zenith, smoothstep(0.4, 0.95, t));

    vec3 sunDir = normalize(vec3(sin(Time * 0.04), 0.10, cos(Time * 0.04)));
    float d = max(dot(dir, sunDir), 0.0);
    base += vec3(1.0, 0.85, 0.65) * pow(d, 180.0) * 4.0;

    // Тонкие облака.
    vec2 cuv = skyUV(dir) * 3.0 + vec2(Time * 0.015, 0.0);
    float c = fbm(cuv) - 0.45;
    c = clamp(c * 1.3, 0.0, 1.0) * smoothstep(0.05, 0.5, dir.y);
    base = mix(base, vec3(1.0, 0.92, 0.85), c * 0.6);

    OutColor = vec4(base * Intensity, 1.0);
}
