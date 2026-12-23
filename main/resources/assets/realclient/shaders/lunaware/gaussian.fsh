#version 330 core
uniform sampler2D Sampler0;
uniform vec2 direction;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord) * 0.2270270270;
    vec2 off1 = direction * 1.3846153846;
    vec2 off2 = direction * 3.2307692308;
    color += texture(Sampler0, texCoord + off1) * 0.3162162162;
    color += texture(Sampler0, texCoord - off1) * 0.3162162162;
    color += texture(Sampler0, texCoord + off2) * 0.0702702703;
    color += texture(Sampler0, texCoord - off2) * 0.0702702703;
    fragColor = vec4(color.rgb, 1.0);
}
