#version 150

uniform sampler2D uCurrent;
uniform sampler2D uHistory;
uniform float uPersistence;

in vec2 vUv;
out vec4 fragColor;

void main() {
    vec4 current = texture(uCurrent, vUv);
    vec4 history = texture(uHistory, vUv);
    fragColor = mix(current, history, clamp(uPersistence, 0.0, 0.98));
}
