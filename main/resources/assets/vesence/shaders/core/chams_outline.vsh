#version 330

#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

layout(std140) uniform ChamsOutline {
    vec4 ColorGlow;
    vec4 Params;
};

out vec3 v_ViewPos;
out vec4 v_Color;

void main() {
    vec3 pos = Position + normalize(Normal) * Params.x;
    gl_Position = ProjMat * vec4(pos, 1.0);
    v_ViewPos = pos;
    v_Color = Color;
}
