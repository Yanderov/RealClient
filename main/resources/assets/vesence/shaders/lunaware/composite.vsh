#version 330 core
layout(location = 0) in vec2 Position;
layout(location = 1) in vec2 UV0;
uniform vec2 screenSize;
out vec2 texCoord;

void main() {
    texCoord = UV0;
    vec2 ndc = vec2(Position.x / screenSize.x * 2.0 - 1.0,
                    1.0 - Position.y / screenSize.y * 2.0);
    gl_Position = vec4(ndc, 0.0, 1.0);
}
