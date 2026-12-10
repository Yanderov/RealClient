#version 150

in vec2 TexCoord;
out vec4 OutColor;

uniform sampler2D DepthBeforeSampler;
uniform sampler2D DepthAfterSampler;
layout(std140) uniform MaskData { vec4 size; };

void main() {
    float depthBefore = texture(DepthBeforeSampler, TexCoord).r;
    float depthAfter = texture(DepthAfterSampler, TexCoord).r;
    // Keep MaskData active for the 1.21.11 pipeline. For valid framebuffer
    // sizes this is exactly Relevant's original 0.0001 threshold.
    float threshold = 0.0001 * size.x / max(size.x, 1.0);
    float result = step(threshold, depthBefore - depthAfter);
    OutColor = vec4(result, result, result, result);
}
