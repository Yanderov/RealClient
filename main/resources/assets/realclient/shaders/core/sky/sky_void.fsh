#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Бездна» — почти чёрное небо с медленно дышащими тёмно-фиолетовыми пятнами.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec3 base = vec3(0.005, 0.0, 0.01);

    vec2 uv = skyUV(dir) * 3.0 + Time * 0.01;
    float n = fbm(uv);
    base += vec3(0.20, 0.0, 0.30) * smoothstep(0.45, 0.85, n) * 0.5;

    // Тонкие звёзды.
    base += vec3(0.6, 0.5, 0.9) * starsField(dir, 0.0015, 1.5);

    // Лёгкий пульс к центру взгляда.
    float pulse = 0.5 + 0.5 * sin(Time * 0.5);
    base += vec3(0.10, 0.0, 0.20) * pulse * 0.1;

    OutColor = vec4(base * Intensity, 1.0);
}
