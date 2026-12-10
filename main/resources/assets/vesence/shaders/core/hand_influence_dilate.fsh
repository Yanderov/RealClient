#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D SourceSampler;

layout(std140) uniform HandInfluenceData {
    vec4 sourceInfo;
    vec4 operationInfo;
};

void main() {
    ivec2 size = ivec2(sourceInfo.xy);
    ivec2 center = clamp(ivec2(texCoord * vec2(size)), ivec2(0), size - 1);
    int radius = operationInfo.z > 0.5 ? int(operationInfo.x) : int(operationInfo.y);
    ivec2 direction = ivec2(operationInfo.zw);
    float occupied = 0.0;
    for (int i = -32; i <= 32; ++i) {
        if (abs(i) > radius) continue;
        ivec2 samplePos = clamp(center + direction * i, ivec2(0), size - 1);
        if (texelFetch(SourceSampler, samplePos, 0).r > 0.5) {
            occupied = 1.0;
            break;
        }
    }
    fragColor = vec4(occupied);
}
