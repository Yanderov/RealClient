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
    float edgeWidth = max(edgeLight, 0.001);
    float edge = smoothstep(-edgeWidth, 0.0, distance);
    edge = edge * edge * (3.0 - 2.0 * edge);
    float innerBandWidth = max(edgeWidth * 4.0, min(halfSize.x, halfSize.y) * 0.16);
    float innerEdge = smoothstep(-innerBandWidth, 0.0, distance);
    innerEdge = innerEdge * innerEdge * (3.0 - 2.0 * innerEdge);
    vec2 radial = normalize(fromCenter + vec2(0.0001));
    float radialWeight = smoothstep(0.08, 0.38, length(fromCenter));
    float innerWeight = innerEdge * radialWeight * step(0.5, innerBlur);
    float perimeterWeight = edge * radialWeight;
    float refraction = distortion * perimeterWeight + innerDistortion * innerWeight;

    vec2 offset = vec2(0.0);
    if (refraction > 0.0001) {
        vec2 wave = vec2(sin(screenUv.y * 9.0 + screenUv.x * 6.0),
                cos(screenUv.x * 8.0 - screenUv.y * 5.0));
        offset = (wave * 0.24 + radial * 0.76) * refraction * pixel;
        // Keep the liquid bend subtle: exosware's lens refraction never throws the
        // backdrop more than a few pixels, the wavy thick rim came from unbounded offsets.
        float offsetPx = length(offset * screenSize);
        if (offsetPx > 6.0) {
            offset *= 6.0 / offsetPx;
        }
    }

    vec3 blurred = smoothBackdrop(clamp(screenUv + offset, vec2(0.0), vec2(1.0)), pixel);
    if (innerEdge > 0.001 && innerBlur > 0.5) {
        float edgeDistortion = innerDistortion * (0.28 + innerEdge * 0.72);
        vec2 radialOffset = radial * (edgeDistortion * pixel) * radialWeight;
        float radialPx = length(radialOffset * screenSize);
        if (radialPx > 6.0) {
            radialOffset *= 6.0 / radialPx;
        }
        vec3 edgeBlur = smoothBackdrop(clamp(screenUv + offset + radialOffset, vec2(0.0), vec2(1.0)), pixel);
        edgeBlur += smoothBackdrop(clamp(screenUv + offset - radialOffset, vec2(0.0), vec2(1.0)), pixel);
        blurred = mix(blurred, edgeBlur * 0.5, innerEdge * 0.70);
    }

    float topShine = clamp(1.0 - (localPoint.y / max(halfSize.y, 1.0) + 1.0) * 0.5, 0.0, 1.0);
    vec3 color = mix(blurred, tintColor.rgb, tintColor.a);
    // Border/highlight like exosware glass.fsh: a thin rim band just inside the
    // SDF edge (their rb2 = difference of two box clamps ~1px apart) plus a soft
    // vertical gradient wash — one crisp line, no thick glowing frame.
    float ew = max(edgeLight, 0.5);
    float depthIn = -distance;
    float rimBand = smoothstep(0.0, ew * 0.6, depthIn) * (1.0 - smoothstep(ew * 0.6, ew * 1.4, depthIn));
    float wideBand = smoothstep(0.0, ew * 1.75, depthIn) * (1.0 - smoothstep(ew * 1.75, ew * 4.0, depthIn));
    float grad = topShine * 0.03 + (1.0 - topShine) * wideBand * 0.05;
    vec3 rimColor = mix(vec3(1.0), tintColor.rgb, 0.35);
    color += (rimColor * rimBand * 0.10 + vec3(grad)) * shine;
    fragColor = vec4(clamp(color, 0.0, 1.0), mask * opacity);
}
