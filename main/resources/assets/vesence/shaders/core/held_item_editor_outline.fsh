#version 150

in vec2 texCoord;
in vec2 texelSize;
out vec4 fragColor;

uniform sampler2D ItemMask;
uniform vec2 OutlineWidths;
uniform vec4 ThemeColor;
uniform vec4 Dynamics;

void main() {
    // Never paint over the item itself: the shader emits only pixels outside its exact mask.
    if (texture(ItemMask, texCoord).r > 0.5) discard;

    float nearest = 100.0;
    for (int x = -4; x <= 4; ++x) {
        for (int y = -4; y <= 4; ++y) {
            vec2 sampleOffset = vec2(float(x), float(y));
            float pixelDistance = max(abs(sampleOffset.x), abs(sampleOffset.y));
            if (pixelDistance < 1.0 || pixelDistance > 4.0) continue;
            vec2 sampleUv = clamp(texCoord + sampleOffset * texelSize, vec2(0.0), vec2(1.0));
            if (texture(ItemMask, sampleUv).r > 0.5) {
                nearest = min(nearest, pixelDistance);
            }
        }
    }
    if (nearest > 4.0) discard;

    // Hard pixel contour matching the reference: white core, dark separator, silver outside.
    vec3 color;
    if (nearest <= 1.0) {
        color = vec3(1.0);
    } else if (nearest <= 2.0) {
        color = vec3(0.055);
    } else {
        color = vec3(0.78);
    }

    float strength = clamp(Dynamics.z, 0.0, 1.0);
    float selected = clamp(Dynamics.w, 0.0, 1.0);
    fragColor = vec4(color, strength * mix(0.82, 1.0, selected));
}