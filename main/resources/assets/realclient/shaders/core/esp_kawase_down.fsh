#version 150

// Порт wave/shader/kawase_down_bloom.glsl (понижающая выборка dual-kawase).

in vec2 texCoord0;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform vec2 offset;
uniform vec2 halfpixel;
uniform vec2 resolution;
// When set, this first pass normalizes each raw entity-capture tap into the
// white silhouette mask used by the Shader ESP bloom pass.
uniform int captureSource;

vec4 sampleInput(vec2 uv) {
    vec4 sampleColor = texture(Sampler0, uv);
    if (captureSource == 0) return sampleColor;
    float coverage = smoothstep(0.005, 0.04, max(sampleColor.r, max(sampleColor.g, sampleColor.b)));
    return vec4(1.0, 1.0, 1.0, coverage);
}

void main() {
    // All passes must use the same framebuffer UV orientation.  Unlike Wave's
    // fixed-function quad, the 1.21 vertex pipeline supplies an explicitly
    // flipped FBO UV, so mixing gl_FragCoord with texCoord0 mirrors samples.
    vec2 uv = texCoord0;
    vec4 sum = sampleInput(uv);
    sum.rgb *= sum.a;
    sum *= 4.0;

    vec2 offsets[4] = vec2[](
        vec2(-1.0, 1.0),
        vec2(1.0, 1.0),
        vec2(1.0, -1.0),
        vec2(-1.0, -1.0)
    );

    for (int i = 0; i < 4; ++i) {
        vec4 smp = sampleInput(uv + offsets[i] * halfpixel * offset);
        smp.rgb *= smp.a;
        sum += smp;
    }

    vec4 result = sum / 8.0;
    fragColor = vec4(result.rgb / max(result.a, 0.001), result.a);
}
