#version 150

// Clean cinematic darkening for the main-menu background. The pass touches
// only the background frame; menu widgets are drawn afterwards at full value.

in vec2 FragCoord;

uniform sampler2D Sampler0;
uniform vec2 Size;
uniform float uAlpha;
uniform float uRainAmount;

out vec4 OutColor;

float luminance(vec3 color) {
    return dot(color, vec3(0.2126, 0.7152, 0.0722));
}

void main() {
    vec2 uv = FragCoord;
    vec4 frame = texture(Sampler0, uv);
    float strength = clamp(uRainAmount, 0.0, 1.0);

    // Aspect-correct elliptical vignette. The wide smooth transition avoids
    // a visible ring around the menu and remains consistent at any resolution.
    float aspect = Size.x / max(Size.y, 1.0);
    vec2 centered = uv - vec2(0.5, 0.48);
    centered.x *= aspect * 0.58;
    float radius = length(centered);
    float edge = smoothstep(0.22, 0.76, radius);
    edge = edge * edge * (3.0 - 2.0 * edge);

    // Dark, but not crushed: the center stays readable and the corners blend
    // naturally into black. A tiny desaturation gives the reference's night look.
    float exposure = mix(0.205, 0.070, edge);
    vec3 muted = mix(vec3(luminance(frame.rgb)), frame.rgb, 0.76);
    vec3 graded = muted * exposure;
    graded *= vec3(0.94, 0.97, 1.0);

    // Gentle highlight compression keeps bright sky and lamps from punching
    // through the dark grade, without sharpening or modifying scene detail.
    graded = graded / (vec3(1.0) + graded * 0.42);
    graded = mix(frame.rgb, graded, strength);

    OutColor = vec4(graded, frame.a * uAlpha);
}
