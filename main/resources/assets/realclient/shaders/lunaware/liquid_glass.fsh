#version 330 core

uniform sampler2D Sampler0;
uniform vec2 rectSize;
uniform vec2 screenSize;
uniform float radius;
uniform float opacity;
uniform float distortion;
uniform float innerDistortion;
uniform float innerBlur;
uniform float edgeLight;
uniform float shine;
uniform vec4 tintColor;

in vec2 texCoord;
out vec4 fragColor;

vec3 smoothBackdrop(vec2 uv, vec2 texel) {
    vec3 color = texture(Sampler0, uv).rgb * 0.34;
    color += texture(Sampler0, uv + vec2(texel.x, 0.0)).rgb * 0.10;
    color += texture(Sampler0, uv - vec2(texel.x, 0.0)).rgb * 0.10;
    color += texture(Sampler0, uv + vec2(0.0, texel.y)).rgb * 0.10;
    color += texture(Sampler0, uv - vec2(0.0, texel.y)).rgb * 0.10;
    color += texture(Sampler0, uv + vec2(texel.x, texel.y)).rgb * 0.065;
    color += texture(Sampler0, uv + vec2(texel.x, -texel.y)).rgb * 0.065;
    color += texture(Sampler0, uv + vec2(-texel.x, texel.y)).rgb * 0.065;
    color += texture(Sampler0, uv - vec2(texel.x, texel.y)).rgb * 0.065;
    return color;
}

float roundedBoxSDF(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

void main() {
    vec2 halfSize = rectSize * 0.5;
    vec2 localPoint = texCoord * rectSize - halfSize;
    float distance = roundedBoxSDF(localPoint, max(halfSize - 1.0, vec2(0.0)), radius);
    float smoothing = clamp(fwidth(distance) * 0.85, 0.5, 1.0);
    float mask = 1.0 - smoothstep(0.0, smoothing, distance);
    if (mask <= 0.001) discard;

    vec2 pixel = 1.0 / max(screenSize, vec2(1.0));
    vec2 screenUv = gl_FragCoord.xy / screenSize;
    vec2 fromCenter = localPoint / max(halfSize, vec2(1.0));
    vec2 radial = normalize(fromCenter + vec2(0.0001));

    // exosware glass.fsh lens rim, ported 1:1 (LensRefraction 0.1, LensPow 0.5,
    // LensSin 1.87 in every GUI/HUD call): the backdrop is pulled smoothly toward
    // the rect center within the outer 10% of the height. No wave, no separate
    // inner band, and no drawn outline — their Lighting is 0 in GUI/HUD calls,
    // so the edge is formed by the lens bend and the tint boundary alone.
    // Pull is capped at 3px (scaled by the strength slider, clamped) so the rim
    // stays a soft bend instead of a wobbly frame; readability comes from the tint.
    float refrPx = max(rectSize.y * 0.1, 1.0);
    float lensT = clamp(-distance / refrPx, 0.0, 1.0);
    float lensPull = (1.0 - sin(pow(lensT, 0.5) * 1.87)) * 3.0;
    lensPull *= clamp(distortion / 30.0, 0.25, 1.75);
    vec2 offset = -radial * lensPull * pixel;

    vec3 blurred = smoothBackdrop(clamp(screenUv + offset, vec2(0.0), vec2(1.0)), pixel);

    float topShine = clamp(1.0 - (localPoint.y / max(halfSize.y, 1.0) + 1.0) * 0.5, 0.0, 1.0);
    vec3 color = mix(blurred, tintColor.rgb, tintColor.a);
    // exosware gradient wash at its real scale (~0.025-0.05): a whisper of sheen
    // at the top, no rim line anywhere.
    color += vec3(0.04) * topShine * shine;
    fragColor = vec4(clamp(color, 0.0, 1.0), mask * opacity);
}
