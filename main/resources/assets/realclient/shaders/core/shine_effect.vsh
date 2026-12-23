#version 150

uniform vec2 uViewport;
uniform vec4 uDrawBounds;

out vec2 vPixelPos;

void main() {
    vec2 positions[6] = vec2[](
        vec2(0.0, 0.0),
        vec2(1.0, 0.0),
        vec2(1.0, 1.0),
        vec2(0.0, 0.0),
        vec2(1.0, 1.0),
        vec2(0.0, 1.0)
    );
    vec2 unit = positions[gl_VertexID];
    vec2 pixel = uDrawBounds.xy + unit * uDrawBounds.zw;
    gl_Position = vec4(
        (pixel.x / uViewport.x) * 2.0 - 1.0,
        1.0 - (pixel.y / uViewport.y) * 2.0,
        0.0, 1.0);

    vPixelPos = pixel;
}
