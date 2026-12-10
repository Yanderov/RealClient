#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D RawMask;

layout(std140) uniform HandMaskUniforms {
    vec2 TexelSize;
    vec2 GlowSides;
};

void main() {
    vec4 center = texture(RawMask, texCoord);
    float axis = texture(RawMask, texCoord + vec2(TexelSize.x, 0.0)).a;
    axis += texture(RawMask, texCoord - vec2(TexelSize.x, 0.0)).a;
    axis += texture(RawMask, texCoord + vec2(0.0, TexelSize.y)).a;
    axis += texture(RawMask, texCoord - vec2(0.0, TexelSize.y)).a;
    float diagonal = texture(RawMask, texCoord + TexelSize).a;
    diagonal += texture(RawMask, texCoord - TexelSize).a;
    diagonal += texture(RawMask, texCoord + vec2(TexelSize.x, -TexelSize.y)).a;
    diagonal += texture(RawMask, texCoord + vec2(-TexelSize.x, TexelSize.y)).a;

    float mask = center.a * 0.58 + axis * 0.085 + diagonal * 0.025;
    mask = smoothstep(0.02, 0.72, mask);
    // Keep the silhouette in red for local effects and alpha for Phobia shaders.
    mask = clamp(mask, 0.0, 1.0);
    fragColor = vec4(mask, mask, mask, mask);
}
