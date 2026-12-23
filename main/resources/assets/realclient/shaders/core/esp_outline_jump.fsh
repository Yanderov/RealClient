#version 150

in vec2 texCoord0;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform vec2 texelSize;
uniform vec2 resolution;
uniform float stepSize;

void main() {
    vec4 best = texture(Sampler0, texCoord0);
    float bestDistance = best.b > 0.5
        ? dot((best.xy - texCoord0) * resolution, (best.xy - texCoord0) * resolution)
        : 1e20;

    for (int x = -1; x <= 1; ++x) {
        for (int y = -1; y <= 1; ++y) {
            vec4 candidate = texture(Sampler0, texCoord0 + vec2(x, y) * texelSize * stepSize);
            if (candidate.b <= 0.5) continue;
            vec2 delta = (candidate.xy - texCoord0) * resolution;
            float candidateDistance = dot(delta, delta);
            if (candidateDistance < bestDistance) {
                best = candidate;
                bestDistance = candidateDistance;
            }
        }
    }
    fragColor = best;
}
