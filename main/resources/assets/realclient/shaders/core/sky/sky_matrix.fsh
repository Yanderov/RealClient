#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Матрица» — поток зелёных глифов по чёрному небу.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec3 base = vec3(0.0, 0.02, 0.0);

    vec2 uv = skyUV(dir) * vec2(120.0, 60.0);
    vec2 cell = floor(uv);
    vec2 fp = fract(uv);

    // Вертикальный сдвиг каждой колонки.
    float colSeed = hash11(cell.x);
    float yShift = Time * (1.5 + colSeed * 2.5) + colSeed * 100.0;
    float row = floor(uv.y + yShift);
    float glyph = hash12(vec2(cell.x, row));

    // Лидер ярче.
    float head = smoothstep(0.0, 0.05, fract(uv.y + yShift));
    float bright = smoothstep(0.05, 0.0, fract(uv.y + yShift));
    float trail = exp(-fract(-uv.y + yShift) * 4.0);

    float symbol = step(0.5, glyph) * smoothstep(0.05, 0.5, fp.x) *
                   smoothstep(0.05, 0.5, 1.0 - fp.x) *
                   smoothstep(0.05, 0.5, fp.y) *
                   smoothstep(0.05, 0.5, 1.0 - fp.y);

    vec3 col = vec3(0.05, 1.0, 0.25) * symbol * trail;
    col += vec3(0.7, 1.0, 0.7) * symbol * bright;

    base += col;

    OutColor = vec4(base * Intensity, 1.0);
}
