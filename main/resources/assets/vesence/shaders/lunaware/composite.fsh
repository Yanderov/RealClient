#version 330 core
uniform sampler2D Sampler0;
uniform vec2 rectSize;
uniform vec2 screenSize;
uniform float radius;
uniform float opacity;

in vec2 texCoord;
out vec4 fragColor;

float roundSDF(vec2 p, vec2 b, float r) {
    return length(max(abs(p) - b, 0.0)) - r;
}

void main() {
    vec2 rectHalf = rectSize * 0.5;
    float distance = roundSDF(rectHalf - texCoord * rectSize,
            max(rectHalf - radius - 1.0, vec2(0.0)), radius);
    float antialias = clamp(fwidth(distance) * 0.85, 0.5, 1.0);
    float mask = 1.0 - smoothstep(0.0, antialias, distance);
    if (mask <= 0.001) discard;

    vec2 screenUv = gl_FragCoord.xy / screenSize;
    vec2 texel = 1.0 / screenSize;
    vec3 blurred = texture(Sampler0, screenUv).rgb * 0.26;
    blurred += texture(Sampler0, screenUv + vec2(texel.x, 0.0)).rgb * 0.09;
    blurred += texture(Sampler0, screenUv - vec2(texel.x, 0.0)).rgb * 0.09;
    blurred += texture(Sampler0, screenUv + vec2(0.0, texel.y)).rgb * 0.09;
    blurred += texture(Sampler0, screenUv - vec2(0.0, texel.y)).rgb * 0.09;
    blurred += texture(Sampler0, screenUv + vec2(texel.x, texel.y)).rgb * 0.055;
    blurred += texture(Sampler0, screenUv + vec2(texel.x, -texel.y)).rgb * 0.055;
    blurred += texture(Sampler0, screenUv + vec2(-texel.x, texel.y)).rgb * 0.055;
    blurred += texture(Sampler0, screenUv - vec2(texel.x, texel.y)).rgb * 0.055;
    blurred += texture(Sampler0, screenUv + vec2(2.0 * texel.x, 0.0)).rgb * 0.04;
    blurred += texture(Sampler0, screenUv - vec2(2.0 * texel.x, 0.0)).rgb * 0.04;
    blurred += texture(Sampler0, screenUv + vec2(0.0, 2.0 * texel.y)).rgb * 0.04;
    blurred += texture(Sampler0, screenUv - vec2(0.0, 2.0 * texel.y)).rgb * 0.04;

    fragColor = vec4(blurred, mask * opacity);
}
