#version 150

// Minimal attribute-based vertex stage for Renderer2D.drawRainTexture.
// It deliberately avoids Minecraft's JSON-shader imports, because this shader
// is compiled directly by the custom Renderer2D pipeline.

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat3 uMatrix;
uniform vec2 uViewport;

out vec2 FragCoord;

void main() {
    vec2 pixelPos = (uMatrix * vec3(Position.xy, 1.0)).xy;
    gl_Position = vec4(
        pixelPos.x / uViewport.x * 2.0 - 1.0,
        1.0 - pixelPos.y / uViewport.y * 2.0,
        0.0,
        1.0
    );
    FragCoord = UV0;
}
