#version 150

in vec2 texCoord0;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D SeedTexture;
uniform sampler2D DissolveMask;
uniform vec2 resolution;
uniform vec4 color;
uniform float radius;
uniform int dissolveEnabled;
uniform float dissolveOpacity;
uniform float dissolveTime;
uniform int captureSource;

float sourceCoverage(vec2 uv) {
    vec4 source = texture(Sampler0, uv);
    return captureSource == 0 ? source.a
        : smoothstep(0.005, 0.04, max(source.r, max(source.g, source.b)));
}

void main() {
    // The mask keeps the original model free from the external outline.
    if (sourceCoverage(texCoord0) > 0.01) discard;

    vec4 seed = texture(SeedTexture, texCoord0);
    if (seed.b <= 0.5) discard;
    vec2 delta = (seed.xy - texCoord0) * resolution;
    float distanceToModel = length(delta);
    float alpha = clamp(radius - distanceToModel + 1.0, 0.0, 1.0);
    if (alpha <= 0.0) discard;

    if (dissolveEnabled != 0) alpha *= texture(DissolveMask, texCoord0).a;
    if (alpha <= 0.0) discard;
    fragColor = vec4(color.rgb, color.a * alpha);
}
