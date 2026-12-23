#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Кристалл» — гранёное небо в холодных голубых отражениях.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec3 base = vec3(0.05, 0.10, 0.20);

    vec2 uv = skyUV(dir) * 8.0;
    vec2 cell = floor(uv);
    vec2 fp = fract(uv) - 0.5;
    float facet = hash12(cell);
    vec3 col = mix(vec3(0.40, 0.70, 1.00), vec3(0.20, 0.95, 0.95), facet);

    float edge = smoothstep(0.4, 0.45, length(fp));
    base = mix(col, base, edge * 0.85);

    // «Блики» — ползут по кристаллу.
    float shine = smoothstep(0.7, 1.0, sin(uv.x + uv.y + Time));
    base += vec3(1.0) * shine * 0.4;

    OutColor = vec4(base * Intensity, 1.0);
}
