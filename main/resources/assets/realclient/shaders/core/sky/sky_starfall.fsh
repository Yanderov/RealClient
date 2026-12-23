#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Звездопад» — частые падающие звёзды по плотному звёздному небу.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.02, 0.02, 0.06), vec3(0.0, 0.0, 0.03), t);
    base += vec3(starsField(dir, 0.006, 5.0));

    vec2 uv = skyUV(dir) * vec2(6.0, 12.0);
    float trails = 0.0;
    for (int i = 0; i < 12; i++) {
        float fi = float(i);
        float seed = hash11(fi * 1.7);
        float lifeT = mod(Time * (0.8 + seed * 1.0) + seed * 4.7, 2.5);
        if (lifeT > 0.9) continue;
        vec2 origin = vec2(fract(seed * 7.31) * 8.0, 1.4 - seed * 0.8);
        vec2 dirM = normalize(vec2(1.0, -0.9));
        vec2 head = origin + dirM * lifeT * 4.0;
        vec2 dlt = uv - head;
        float along = dot(dlt, dirM);
        float perp  = dlt.x * -dirM.y + dlt.y * dirM.x;
        trails += smoothstep(0.0, 0.5, -along) *
                  exp(-along * 2.5) *
                  exp(-perp * perp * 1200.0);
    }
    base += vec3(0.95, 0.95, 1.0) * trails * 1.6;

    OutColor = vec4(base * Intensity, 1.0);
}
