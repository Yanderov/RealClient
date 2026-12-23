#version 150

in vec2 TexCoord;
out vec4 OutColor;

uniform sampler2D SourceSampler;
layout(std140) uniform GaussianData {
    vec4 directionTexel;
    vec4 gaussianSupport;
    vec4 flags;
};

void main() {
    vec2 direction = directionTexel.xy;
    vec2 texelSize = directionTexel.zw;
    vec3 gaussian = gaussianSupport.xyz;
    int support = int(gaussianSupport.w);
    bool linearSampling = flags.x > 0.5;
    vec4 color = texture(SourceSampler, TexCoord) * gaussian.x;
    float sum = gaussian.x;

    if (linearSampling) {
        for (int i = 1; i <= support; i += 2) {
            gaussian.xy *= gaussian.yz;
            float w1 = gaussian.x;
            gaussian.xy *= gaussian.yz;
            float w2 = gaussian.x;
            float w = w1 + w2;
            vec2 offset = texelSize * direction * ((float(i) * w1 + float(i + 1) * w2) / w);
            color += texture(SourceSampler, TexCoord + offset) * w;
            color += texture(SourceSampler, TexCoord - offset) * w;
            sum += w * 2.0;
        }
    } else {
        for (int i = 1; i <= support; i++) {
            gaussian.xy *= gaussian.yz;
            vec2 offset = texelSize * direction * float(i);
            color += texture(SourceSampler, TexCoord + offset) * gaussian.x;
            color += texture(SourceSampler, TexCoord - offset) * gaussian.x;
            sum += gaussian.x * 2.0;
        }
    }
    OutColor = color / sum;
}
