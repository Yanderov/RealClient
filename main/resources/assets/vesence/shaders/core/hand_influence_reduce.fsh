#version 150

in vec2 texCoord;
out vec4 fragColor;

uniform sampler2D MaskSampler;
uniform sampler2D PreviousTrailSampler;

layout(std140) uniform HandInfluenceData {
    vec4 sourceInfo;
    vec4 operationInfo;
};

void main() {
    ivec2 sourceSize = ivec2(sourceInfo.xy);
    ivec2 gridSize = ivec2(sourceInfo.zw);
    ivec2 cell = clamp(ivec2(texCoord * vec2(gridSize)), ivec2(0), gridSize - 1);
    ivec2 begin = (cell * sourceSize) / gridSize;
    ivec2 end = ((cell + 1) * sourceSize + gridSize - 1) / gridSize;

    float occupied = 0.0;
    for (int y = 0; y < 128; ++y) {
        int sy = begin.y + y;
        if (sy >= end.y || sy >= sourceSize.y) break;
        for (int x = 0; x < 128; ++x) {
            int sx = begin.x + x;
            if (sx >= end.x || sx >= sourceSize.x) break;
            float mask = texelFetch(MaskSampler, ivec2(sx, sy), 0).r;
            float trail = texelFetch(PreviousTrailSampler, ivec2(sx, sy), 0).a;
            if (mask > 0.001 || trail >= 0.005) {
                occupied = 1.0;
                break;
            }
        }
        if (occupied > 0.5) break;
    }
    fragColor = vec4(occupied);
}
