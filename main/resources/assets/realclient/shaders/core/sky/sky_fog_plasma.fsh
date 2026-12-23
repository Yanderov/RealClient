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

float sourceFbm(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    vec3 shift = vec3(100.0);
    for (int i = 0; i < 3; ++i) {
        v += a * sourceNoise(p);
        p = p * 2.0 + shift;
        a *= 0.5;
    }
    return v;
}

void main() {
    vec3 rayW = worldRay(gl_FragCoord.xy);
    float time = Time * 0.3;
    vec3 p = rayW * (SOURCE_SCALE * 0.3 + 0.5);

    vec3 q;
    q.x = sourceFbm(p + vec3(0.0, time * 0.4, 0.0));
    q.y = sourceFbm(p + vec3(1.3, 0.8, time * 0.3));
    q.z = sourceFbm(p + vec3(2.8, time * 0.5, 1.1));

    vec3 r;
    r.x = sourceFbm(p + 1.2 * q + vec3(1.7, 9.2, time * 0.6));
    r.y = sourceFbm(p + 1.2 * q + vec3(8.3, 2.8, time * 0.4));
    r.z = sourceFbm(p + 1.2 * q + vec3(3.2, 1.4, time * 0.5));

    float f = sourceFbm(p + r * 1.8);
    vec3 color2 = vec3(SOURCE_COLOR.b, SOURCE_COLOR.r, SOURCE_COLOR.g);
    vec3 color3 = vec3(1.0) - SOURCE_COLOR * 0.5;
    vec3 finalColor = mix(SOURCE_COLOR, color2, clamp(f * f * 4.0, 0.0, 1.0));
    finalColor = mix(finalColor, color3, clamp(length(q), 0.0, 1.0));
    finalColor = mix(finalColor, SOURCE_COLOR * 1.5, clamp(length(r.xy), 0.0, 1.0));
    finalColor *= f * 1.8 + Intensity * 0.12;

    OutColor = vec4(finalColor, 1.0);
}
