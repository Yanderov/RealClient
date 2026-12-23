#version 150

in vec3 Position;
in vec3 Normal;
out vec3 ProxyPosition;
out vec3 ProxyNormal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

void main() {
    ProxyPosition = Position;
    ProxyNormal = Normal;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
