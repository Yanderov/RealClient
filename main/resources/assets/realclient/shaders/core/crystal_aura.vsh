#version 330

#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;

out vec2 texCoord;
out vec4 vertexColor;
flat out int effectKind;

void main() {
    gl_Position = ProjMat * vec4(Position, 1.0);
    texCoord = vec2(fract(UV0.x), UV0.y);
    effectKind = int(floor(UV0.x));
    vertexColor = Color;
}
