#version 150

in vec3 Position;
in vec2 UV0;

out vec2 texCoord0;

void main() {
    // Every ESP pass is a full-target quad.  The former orthographic matrix
    // maps (0..1) to these exact clip coordinates, so doing it directly avoids
    // three uniform uploads per pass without changing rasterization or UVs.
    gl_Position = vec4(Position.x * 2.0 - 1.0, 1.0 - Position.y * 2.0,
                       Position.z, 1.0);
    texCoord0 = UV0;
}
