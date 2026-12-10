#version 150

uniform vec4 uRect;
uniform vec2 uViewport;

out vec2 vUv;

void main() {
    vec2 positions[6] = vec2[](
        vec2(0.0, 0.0), vec2(1.0, 0.0), vec2(1.0, 1.0),
        vec2(0.0, 0.0), vec2(1.0, 1.0), vec2(0.0, 1.0)
    );

    vec2 local = positions[gl_VertexID];
    vec2 pixel = uRect.xy + local * uRect.zw;
    gl_Position = vec4(
        pixel.x / uViewport.x * 2.0 - 1.0,
        1.0 - pixel.y / uViewport.y * 2.0,
        0.0,
        1.0
    );
    vUv = vec2(local.x, 1.0 - local.y);
}
