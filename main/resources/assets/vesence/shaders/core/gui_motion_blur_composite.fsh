#version 150

uniform sampler2D uCurrent;
uniform sampler2D uHistory;
uniform float uStrength;
uniform float uTrailSoftness;
uniform vec2 uTexel;

in vec2 vUv;
out vec4 fragColor;

vec4 sampleSoftHistory(vec2 uv, float radius) {
    vec2 px = uTexel * radius;

    // 13-tap weighted kernel. The centre keeps text readable while the axial
    // and diagonal taps turn old animation frames into a smooth cinematic tail.
    vec4 color = texture(uHistory, uv) * 0.24;
    color += texture(uHistory, clamp(uv + vec2( px.x, 0.0), vec2(0.0), vec2(1.0))) * 0.10;
    color += texture(uHistory, clamp(uv + vec2(-px.x, 0.0), vec2(0.0), vec2(1.0))) * 0.10;
    color += texture(uHistory, clamp(uv + vec2(0.0,  px.y), vec2(0.0), vec2(1.0))) * 0.10;
    color += texture(uHistory, clamp(uv + vec2(0.0, -px.y), vec2(0.0), vec2(1.0))) * 0.10;

    vec2 diagonal = px * 0.72;
    color += texture(uHistory, clamp(uv + vec2( diagonal.x,  diagonal.y), vec2(0.0), vec2(1.0))) * 0.065;
    color += texture(uHistory, clamp(uv + vec2(-diagonal.x,  diagonal.y), vec2(0.0), vec2(1.0))) * 0.065;
    color += texture(uHistory, clamp(uv + vec2( diagonal.x, -diagonal.y), vec2(0.0), vec2(1.0))) * 0.065;
    color += texture(uHistory, clamp(uv + vec2(-diagonal.x, -diagonal.y), vec2(0.0), vec2(1.0))) * 0.065;

    vec2 farPx = px * 1.75;
    color += texture(uHistory, clamp(uv + vec2( farPx.x, 0.0), vec2(0.0), vec2(1.0))) * 0.025;
    color += texture(uHistory, clamp(uv + vec2(-farPx.x, 0.0), vec2(0.0), vec2(1.0))) * 0.025;
    color += texture(uHistory, clamp(uv + vec2(0.0,  farPx.y), vec2(0.0), vec2(1.0))) * 0.025;
    color += texture(uHistory, clamp(uv + vec2(0.0, -farPx.y), vec2(0.0), vec2(1.0))) * 0.025;
    return color;
}

void main() {
    vec4 current = texture(uCurrent, vUv);
    vec4 historySharp = texture(uHistory, vUv);

    vec3 delta = abs(current.rgb - historySharp.rgb);
    float colorMotion = max(delta.r, max(delta.g, delta.b));
    float alphaMotion = abs(current.a - historySharp.a);
    float motion = smoothstep(0.008, 0.11, max(colorMotion, alphaMotion));

    float blurRadius = mix(0.45, 5.5, clamp((uTrailSoftness - 1.0) / 9.0, 0.0, 1.0));
    vec4 historySoft = sampleSoftHistory(vUv, blurRadius);
    float amount = clamp(uStrength, 0.0, 1.0) * motion;

    fragColor = mix(current, historySoft, amount);
}
