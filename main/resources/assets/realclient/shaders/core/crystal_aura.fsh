#version 330

in vec2 texCoord;
in vec4 vertexColor;
flat in int effectKind;

out vec4 fragColor;

void main() {
    if (vertexColor.a <= 0.001) discard;
    float edge = min(min(texCoord.x, 1.0 - texCoord.x), min(texCoord.y, 1.0 - texCoord.y));
    float rim = 1.0 - smoothstep(0.0, 0.16, edge);
    float alpha = vertexColor.a * (0.16 + rim * 0.72);
    fragColor = vec4(mix(vertexColor.rgb, vec3(1.0), rim * 0.45), alpha);
}
