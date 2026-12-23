#version 150

in vec2 vPixelPos;

uniform vec4 uBounds;
uniform vec4 uClipBounds;
uniform sampler2D uTexture;
uniform vec2 uTextureSize;
uniform float uBlurRadius;
uniform float uOpacity;

out vec4 fragColor;

void main() {
    if (vPixelPos.x < uClipBounds.x || vPixelPos.y < uClipBounds.y
            || vPixelPos.x > uClipBounds.x + uClipBounds.z
            || vPixelPos.y > uClipBounds.y + uClipBounds.w) discard;

    vec2 local = vPixelPos - uBounds.xy;
    if (local.x < 0.0 || local.y < 0.0 || local.x > uBounds.z || local.y > uBounds.w) discard;

    vec2 uv = vec2(vPixelPos.x / uTextureSize.x, 1.0 - vPixelPos.y / uTextureSize.y);
    vec4 layer;
    if (uBlurRadius < 0.05) {
        layer = texture(uTexture, uv);
    } else {
        vec2 texel = 1.0 / max(uTextureSize, vec2(1.0));
        float stepRadius = max(0.15, uBlurRadius / 3.0);
        layer = vec4(0.0);
        float totalWeight = 0.0;
        for (int iy = -3; iy <= 3; iy++) {
            for (int ix = -3; ix <= 3; ix++) {
                vec2 offset = vec2(float(ix), float(iy));
                float weight = exp(-dot(offset, offset) / 7.0);
                layer += texture(uTexture, uv + offset * texel * stepRadius) * weight;
                totalWeight += weight;
            }
        }
        layer /= max(totalWeight, 0.0001);
    }

    float alpha = layer.a * uOpacity;
    if (alpha < 0.002) discard;
    fragColor = vec4(layer.rgb * uOpacity, alpha);
}
