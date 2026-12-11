#version 330

#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

out vec2 texCoord;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * vec4(Position, 1.0);
    texCoord = UV0;
    vertexColor = Color;
}
