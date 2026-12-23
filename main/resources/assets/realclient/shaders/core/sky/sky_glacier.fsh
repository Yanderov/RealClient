#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Ледник» — холодное бирюзовое небо в трещинах льда.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.65, 0.85, 0.95), vec3(0.20, 0.45, 0.70), t);

    vec2 uv = skyUV(dir) * 8.0;
    float c1 = abs(fbm(uv) - 0.5);
    float c2 = abs(fbm(uv * 1.5 + 9.0) - 0.5);
    float cracks = smoothstep(0.07, 0.0, min(c1, c2));
    base = mix(base, vec3(0.85, 0.95, 1.0), cracks * 0.7);

    // Поблёскивания
    float glints = smoothstep(0.92, 1.0, fbm(uv * 3.0 + Time * 0.15));
    base += vec3(1.0) * glints * 0.5;

    OutColor = vec4(base * Intensity, 1.0);
}
