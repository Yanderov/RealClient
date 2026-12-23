#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Радуга» — плавные радужные градиенты по всему небу.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec2 uv = skyUV(dir);
    float h = fract(uv.x * 1.0 + uv.y * 0.5 + Time * 0.05);

    // HSL → RGB через простой синусный трюк
    vec3 col = 0.5 + 0.5 * cos(6.2831 * (vec3(0.0, 0.33, 0.66) + h));

    // Лёгкие облака сверху, чтобы было приятно.
    vec2 cuv = skyUV(dir) * 4.0 + vec2(Time * 0.03, 0.0);
    float clouds = fbm(cuv) - 0.45;
    clouds = clamp(clouds * 1.4, 0.0, 1.0) * smoothstep(0.05, 0.5, dir.y);
    col = mix(col, vec3(1.0), clouds * 0.5);

    OutColor = vec4(col * Intensity, 1.0);
}
