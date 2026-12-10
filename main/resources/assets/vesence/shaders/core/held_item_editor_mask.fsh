#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D BeforeColor;
uniform sampler2D AfterColor;
uniform sampler2D BeforeDepth;
uniform sampler2D AfterDepth;
uniform float ColorThreshold;
uniform float DepthThreshold;

void main() {
    vec4 beforeColor = texture(BeforeColor, texCoord);
    vec4 afterColor = texture(AfterColor, texCoord);
    vec3 difference = abs(afterColor.rgb - beforeColor.rgb);
    float colorDifference = max(difference.r, max(difference.g, difference.b));

    float beforeDepth = texture(BeforeDepth, texCoord).r;
    float afterDepth = texture(AfterDepth, texCoord).r;
    bool becameVisible = beforeDepth - afterDepth > DepthThreshold;
    bool changedColor = colorDifference > ColorThreshold;
    float itemPixel = (becameVisible || changedColor) ? 1.0 : 0.0;
    fragColor = vec4(itemPixel, itemPixel, itemPixel, 1.0);
}
