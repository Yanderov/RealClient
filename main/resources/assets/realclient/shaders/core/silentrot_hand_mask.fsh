#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D BeforeTexture;
uniform sampler2D AfterTexture;
uniform sampler2D BeforeDepth;
uniform sampler2D AfterDepth;

layout(std140) uniform HandMaskUniforms {
    vec2 TexelSize;
    vec2 GlowSides;
};

void main() {
    bool rightSide = texCoord.x >= 0.5;
    bool selectedRightSide = GlowSides.y > 0.5;
    bool selectedLeftSide = GlowSides.x > 0.5;
    if ((rightSide && !selectedRightSide) || (!rightSide && !selectedLeftSide)) {
        fragColor = vec4(0.0);
        return;
    }

    vec4 beforeColor = texture(BeforeTexture, texCoord);
    vec4 afterColor = texture(AfterTexture, texCoord);
    float colorDelta = length(afterColor.rgb - beforeColor.rgb);
    float alphaDelta = abs(afterColor.a - beforeColor.a);
    float beforeDepth = texture(BeforeDepth, texCoord).r;
    float afterDepth = texture(AfterDepth, texCoord).r;
    float depthDelta = abs(afterDepth - beforeDepth);

    float colorMask = smoothstep(0.012, 0.085, colorDelta + alphaDelta * 0.35);
    float depthMask = smoothstep(0.000001, 0.00012, depthDelta);
    fragColor = vec4(afterColor.rgb, max(colorMask, depthMask));
}
