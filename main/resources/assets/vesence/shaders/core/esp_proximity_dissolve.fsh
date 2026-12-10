#version 150

// Renders the captured player through the shared, precomputed fracture mask.
in vec2 texCoord0;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D DissolveMask;
uniform vec3 accentColor;
uniform float opacity;
uniform float time;

void main() {
    vec4 source = texture(Sampler0, texCoord0);
    float visible = texture(DissolveMask, texCoord0).a;
    if (visible <= 0.001) discard;

    // The mask red channel identifies cells currently on a fracture edge.
    float edge = texture(DissolveMask, texCoord0).r;
    vec3 fracturedColor = mix(source.rgb, accentColor, edge * (0.35 + (1.0 - opacity) * 0.55));
    fragColor = vec4(fracturedColor, visible);
}
