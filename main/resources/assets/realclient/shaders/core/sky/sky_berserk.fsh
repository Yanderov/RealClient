#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;
out vec4 OutColor;

mat2 rotate2d(float angle) {
    float c = cos(angle);
    float s = sin(angle);
    return mat2(c, s, -s, c);
}

uint wangHash(uint seed) {
    seed = (seed ^ 61u) ^ (seed >> 16u);
    seed *= 9u;
    seed ^= seed >> 4u;
    seed *= 668265261u;
    seed ^= seed >> 15u;
    return seed;
}

float randomFloat(float state) {
    return float(wangHash(uint(state))) / 4294967296.0;
}

vec2 randomFloat(vec2 state) {
    return vec2(
        randomFloat(state.x + state.y * 1024.0),
        randomFloat(state.x * 512.0 + state.y * 2048.0)
    );
}

float perlinNoiseOctave(vec2 p) {
    const float offsetStep = 1.0;
    const float gridSize = 10.0;
    vec2 id = floor(p * gridSize);

    float upperLeft = randomFloat(id + vec2(0.0, 0.0)).x;
    float upperRight = randomFloat(id + vec2(offsetStep, 0.0)).x;
    float lowerLeft = randomFloat(id + vec2(0.0, offsetStep)).x;
    float lowerRight = randomFloat(id + vec2(offsetStep, offsetStep)).x;

    vec2 st = smoothstep(0.0, 1.0, fract(p * gridSize));
    float upperMix = mix(upperLeft, upperRight, st.x);
    float lowerMix = mix(lowerLeft, lowerRight, st.x);
    return mix(upperMix, lowerMix, st.y);
}

float perlinNoise(vec2 p) {
    float currentNoise = 0.0;
    for (int octave = 0; octave < 5; octave++) {
        float frequency = exp2(float(octave));
        currentNoise += perlinNoiseOctave(p * frequency) / exp2(float(octave + 1));
    }
    return currentNoise;
}

vec3 berserkColor(vec3 viewDir) {
    vec2 uv = viewDir.xy;
    float lenUV = length(uv);
    vec3 col = mix(vec3(0.8, 0.05, 0.05), vec3(0.0), lenUV);

    float angle = atan(uv.y, uv.x);
    float redShineRadius = lenUV
        + perlinNoise(vec2(angle + 4.0, Time * 0.01)) * 0.8 + 0.1;
    col = mix(vec3(0.8, 0.05, 0.05), col, clamp(redShineRadius, 0.0, 1.0));

    float yellowHaloRadius = perlinNoise(
        vec2(cos(angle), sin(angle)) + vec2(4.0, 2.0 + Time * 0.05)
    ) * 0.02 + 0.42;
    vec3 shineColor = mix(vec3(0.95, 0.95, 0.3), vec3(0.7, 0.0, 0.0),
                          clamp(lenUV * 7.0 - 2.7, 0.0, 1.0));
    col += shineColor * (1.0 - smoothstep(yellowHaloRadius - 0.03, yellowHaloRadius, lenUV));

    col = mix(vec3(0.50, 0.98, 0.98), col, lenUV * 2.0);
    col = mix(col, vec3(0.8, 0.05, 0.05), 1.0 - smoothstep(0.39, 0.41, lenUV));

    float moonRadius = 0.38 + perlinNoise(vec2(sin(angle) + 3.0, 0.0)) * 0.02;
    col = mix(col, vec3(0.1, 0.02, 0.02),
              1.0 - smoothstep(moonRadius - 0.04, moonRadius, lenUV));

    uv *= rotate2d(0.3);
    float fogShape = pow(max(1.0 - uv.y * uv.y, 0.0), 4.0)
                   * 0.8 * min(lenUV * 1.5, 1.0);
    col = mix(col, vec3(0.6, 0.2, 0.2),
              perlinNoise(uv + vec2(Time * 0.05, 0.0) + vec2(4.0)) * fogShape);
    col = mix(col, vec3(0.6, 0.2, 0.2),
              perlinNoise(uv + vec2(Time * 0.01, 0.0) + vec2(2.0)) * fogShape);

    // The original ShaderToy effect was screen-centered. This mask anchors it
    // to one direction in the world and prevents a mirrored copy behind it.
    float frontHemisphere = smoothstep(-0.05, 0.20, viewDir.z);
    return mix(vec3(0.012, 0.002, 0.004), col, frontHemisphere);
}

void main() {
    vec3 viewDir = worldRay(gl_FragCoord.xy);
    OutColor = vec4(berserkColor(viewDir) * Intensity, 1.0);
}
