#version 330

uniform sampler2D Sampler0;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    vec4 sampled = texture(Sampler0, texCoord);
    float alpha = sampled.a;
    if (alpha <= 0.001) discard;
    fragColor = vec4(vertexColor.rgb * sampled.rgb, vertexColor.a * alpha);
}
