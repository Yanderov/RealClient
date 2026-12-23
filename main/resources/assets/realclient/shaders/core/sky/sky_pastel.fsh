#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Пастель» — мягкие переливы лимонад-розового и мятного.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec2 uv = skyUV(dir);
    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);

    vec3 c1 = vec3(0.95, 0.85, 0.95);
    vec3 c2 = vec3(0.85, 0.95, 0.95);
    vec3 c3 = vec3(0.95, 0.95, 0.80);
    float a = 0.5 + 0.5 * sin(uv.x * 3.0 + Time * 0.2);
    float b = 0.5 + 0.5 * sin(uv.y * 3.0 - Time * 0.15);
    vec3 base = mix(c1, c2, a);
    base = mix(base, c3, b);
    base = mix(base, vec3(0.65, 0.70, 0.95), t * 0.4);

    // Мягкие облака
    vec2 cuv = skyUV(dir) * 3.0 + vec2(Time * 0.02, 0.0);
    float clouds = fbm(cuv) - 0.45;
    clouds = clamp(clouds * 1.4, 0.0, 1.0) * smoothstep(0.0, 0.5, dir.y);
    base = mix(base, vec3(1.0), clouds * 0.5);

    OutColor = vec4(base * Intensity, 1.0);
}
