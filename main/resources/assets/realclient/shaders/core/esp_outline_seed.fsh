#version 150

in vec2 texCoord0;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform int captureSource;

void main() {
    // Store the closest known solid pixel in RG; B marks a valid seed.
    vec4 source = texture(Sampler0, texCoord0);
    float coverage = captureSource == 0 ? source.a
        : smoothstep(0.005, 0.04, max(source.r, max(source.g, source.b)));
    fragColor = coverage > 0.01 ? vec4(texCoord0, 1.0, 1.0) : vec4(-1.0, -1.0, 0.0, 0.0);
}
