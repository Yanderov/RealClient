#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;
out vec4 OutColor;

const vec3 SOURCE_COLOR = vec3(0.0, 0.5882353, 1.0);
const float SOURCE_SCALE = 5.0;
const mat3 SOURCE_MATRIX = mat3(
     0.00,  0.80,  0.60,
    -0.80,  0.36, -0.48,
    -0.60, -0.48,  0.64
);

float sourceHash(vec3 p) {
    p = fract(p * vec3(443.897, 441.423, 437.195));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float sourceNoise(vec3 x) {
    vec3 p = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(sourceHash(p + vec3(0, 0, 0)), sourceHash(p + vec3(1, 0, 0)), f.x),
            mix(sourceHash(p + vec3(0, 1, 0)), sourceHash(p + vec3(1, 1, 0)), f.x), f.y),
        mix(mix(sourceHash(p + vec3(0, 0, 1)), sourceHash(p + vec3(1, 0, 1)), f.x),
            mix(sourceHash(p + vec3(0, 1, 1)), sourceHash(p + vec3(1, 1, 1)), f.x), f.y),
        f.z
    );
}

float sourceFbm(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; ++i) {
        v += a * sourceNoise(p);
        p = SOURCE_MATRIX * p * 2.02;
        a *= 0.5;
    }
    return v;
}

void main() {
    vec3 rayW = worldRay(gl_FragCoord.xy);
    vec3 p = rayW * (SOURCE_SCALE * 0.3 + 0.15);
    float t = Time * 0.04;

    vec3 q = vec3(
        sourceFbm(p + vec3(0.0, t, 0.0)),
        sourceFbm(p + vec3(1.7, 0.4, t * 0.8)),
        sourceFbm(p + vec3(2.4, t * 1.2, 0.5))
    );

    float density = sourceFbm(p + q * 1.3);
    float innerCore = sourceFbm(p * 1.6 + q * 2.0 - vec3(0.0, t * 0.5, 0.0));
    vec3 mysteryGlowColor = mix(vec3(SOURCE_COLOR.b, SOURCE_COLOR.r, SOURCE_COLOR.g),
                                vec3(0.2, 0.8, 1.0), 0.35);
    vec3 voidDark = vec3(0.001, 0.001, 0.004);
    float cloudShape = pow(clamp(density, 0.0, 1.0), 2.2);
    vec3 finalColor = mix(voidDark, SOURCE_COLOR * 0.45, cloudShape);
    float corePower = pow(clamp(innerCore * density, 0.0, 1.0), 2.0);
    finalColor += mysteryGlowColor * corePower * (1.8 + Intensity * 0.16);

    OutColor = vec4(finalColor, 1.0);
}
