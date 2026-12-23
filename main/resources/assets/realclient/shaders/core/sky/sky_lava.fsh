#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Лава» — текущая лава на месте неба.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec2 uv = skyUV(dir) * 6.0 + vec2(Time * 0.07, Time * 0.05);
    float n = fbm(uv);
    float n2 = fbm(uv * 2.4 - 7.0 - Time * 0.04);
    float lava = clamp(n * 0.7 + n2 * 0.5, 0.0, 1.5);

    vec3 cool = vec3(0.30, 0.05, 0.02);
    vec3 mid  = vec3(1.00, 0.45, 0.10);
    vec3 hot  = vec3(1.00, 0.95, 0.55);
    vec3 base = mix(cool, mid, smoothstep(0.2, 0.7, lava));
    base = mix(base, hot, smoothstep(0.7, 1.1, lava));

    // Корка
    float crust = smoothstep(0.0, 0.18, abs(n - n2));
    base = mix(base, vec3(0.03, 0.01, 0.01), crust * 0.5);

    OutColor = vec4(base * Intensity, 1.0);
}
