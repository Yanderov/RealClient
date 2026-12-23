#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;
out vec4 OutColor;

const vec3 SOURCE_COLOR = vec3(0.0, 0.5882353, 1.0);
const float SOURCE_SCALE = 5.0;

float sourceHash(vec3 p) {
    p = fract(p * vec3(443.8975, 397.2973, 491.1871));
    p += dot(p, p.yxz + 19.19);
    return fract((p.x + p.y) * p.z);
}

float sourceNoise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(sourceHash(i), sourceHash(i + vec3(1.0, 0.0, 0.0)), f.x),
            mix(sourceHash(i + vec3(0.0, 1.0, 0.0)), sourceHash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
        mix(mix(sourceHash(i + vec3(0.0, 0.0, 1.0)), sourceHash(i + vec3(1.0, 0.0, 1.0)), f.x),
            mix(sourceHash(i + vec3(0.0, 1.0, 1.0)), sourceHash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y),
        f.z
    );
}

void main() {
    vec3 rayW = worldRay(gl_FragCoord.xy);
    vec3 darkBackground = SOURCE_COLOR * 0.02;
    float time = Time * 0.4;
    vec3 p = rayW * (SOURCE_SCALE * 0.4 + 0.8);
    vec3 warp = vec3(
        sourceNoise(p + vec3(0.0, time * 0.8, 0.0)),
        sourceNoise(p + vec3(time * 0.6, 12.4, time * 0.4)),
        sourceNoise(p + vec3(27.1, 0.0, time * 0.7))
    ) * 1.2;

    vec3 distortedRay = normalize(rayW + warp * 0.45);
    float lineBloom = 0.0;
    float lineCore = 0.0;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float wave = sin(distortedRay.x * 2.5 + time + fi * 1.8)
                   * cos(distortedRay.z * 2.5 - time * 0.6 + fi * 0.7) * 0.45;
        float organicBend = (sourceNoise(distortedRay * 2.0
                              + vec3(time * 0.3, fi * 4.0, time * 0.2)) - 0.5) * 0.6;
        float targetY = (fi - 1.5) * 0.3 + wave + organicBend;
        float dist = abs(rayW.y - targetY);
        lineCore += exp(-110.0 * dist);
        lineBloom += exp(-11.0 * dist);
    }

    vec3 brightColor = SOURCE_COLOR * (2.0 + Intensity * 0.20);
    vec3 bloomColor = SOURCE_COLOR * (0.6 + Intensity * 0.10);
    vec3 finalColor = darkBackground + bloomColor * lineBloom + brightColor * lineCore;

    OutColor = vec4(finalColor, 1.0);
}
