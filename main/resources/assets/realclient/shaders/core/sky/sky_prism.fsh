#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Призма» — преломление света на гранях невидимой призмы.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec2 uv = skyUV(dir);
    vec3 base = vec3(0.02);

    // 3 «полосы» света, сдвинутых по y и слегка расходящихся.
    for (int i = 0; i < 7; i++) {
        float fi = float(i);
        float h = fi / 7.0;
        float center = 0.0 + 0.45 * sin(Time * 0.2 + fi * 0.6);
        float width = 0.04 + 0.02 * sin(Time + fi);
        float beam = smoothstep(width, 0.0, abs(uv.y - center));
        vec3 col = 0.5 + 0.5 * cos(6.2831 * (vec3(0.0, 0.33, 0.66) + h));
        base += col * beam * 0.6;
    }

    // Лёгкий звёздный фон.
    base += vec3(starsField(dir, 0.002, 5.0));

    OutColor = vec4(base * Intensity, 1.0);
}
