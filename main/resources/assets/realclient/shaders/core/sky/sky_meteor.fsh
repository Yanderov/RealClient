#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Метеоры» — тёмное небо с редкими длинными следами падающих камней.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.02, 0.02, 0.05), vec3(0.01, 0.01, 0.03), t);

    base += vec3(starsField(dir, 0.004, 4.0));

    // Несколько метеоров: каждый — диагональная полоса с движущейся головой.
    vec2 uv = skyUV(dir) * vec2(4.0, 8.0);
    float meteors = 0.0;
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        float seed = hash11(fi);
        float lifeT = mod(Time * (0.6 + seed * 0.6) + seed * 7.0, 4.0);
        if (lifeT > 1.4) continue;
        vec2 origin = vec2(seed * 6.28, 1.6 - seed * 1.0);
        vec2 dirM = normalize(vec2(1.0, -0.8));
        vec2 head = origin + dirM * lifeT * 2.5;
        vec2 dlt = uv - head;
        float along = dot(dlt, dirM);
        float perp  = dlt.x * -dirM.y + dlt.y * dirM.x;
        float trail = smoothstep(0.0, 0.6, -along) *
                      exp(-along * 1.6) *
                      exp(-perp * perp * 600.0);
        meteors += trail;
    }
    base += vec3(1.0, 0.85, 0.7) * meteors * 1.6;

    OutColor = vec4(base * Intensity, 1.0);
}
