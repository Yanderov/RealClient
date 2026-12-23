#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Космос» — глубокая синева с туманностями и плотным звёздным полем.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    // Базовый градиент: тёмный горизонт → угольно-синий зенит.
    float t = dir.y * 0.5 + 0.5;
    vec3 base = mix(vec3(0.02, 0.02, 0.06), vec3(0.05, 0.07, 0.18), t);

    // Туманность: фиолетовые и бирюзовые волны через FBM.
    vec2 nuv = skyUV(dir) * 6.0 + Time * 0.02;
    float n = fbm(nuv) - 0.5;
    vec3 nebulaA = vec3(0.45, 0.20, 0.85);
    vec3 nebulaB = vec3(0.10, 0.55, 0.95);
    vec3 nebula = mix(nebulaA, nebulaB, smoothstep(-0.3, 0.4, n));
    base += nebula * smoothstep(0.0, 0.5, n) * 0.55;

    // Звёзды
    float stars = starsField(dir, 0.0035, 6.0);
    base += vec3(stars);

    OutColor = vec4(base * Intensity, 1.0);
}
