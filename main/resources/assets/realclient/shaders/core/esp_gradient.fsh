#version 150

in vec2 texCoord0;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D DissolveMask;
uniform vec2 location;
uniform vec2 rectSize;
uniform vec4 color1;
uniform vec4 color2;
uniform vec4 color3;
uniform int colorCount;
uniform float yOffset;
uniform float gradStrength;
uniform int animate;
uniform int maskSource;
uniform int dissolveEnabled;
uniform float dissolveOpacity;
uniform float dissolveTime;

const float NOISE = 0.5 / 255.0;
const float TWO_PI = 6.2831853;

vec3 rgbToHsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + 1e-10)), d / (q.x + 1e-10), q.x);
}
vec3 hsvToRgb(vec3 c) {
    vec3 p = abs(fract(c.xxx + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}
vec3 vividMix(vec3 a, vec3 b, float t) {
    vec3 ah = rgbToHsv(a), bh = rgbToHsv(b);
    if (ah.y < .035) ah.x = bh.x;
    if (bh.y < .035) bh.x = ah.x;
    float delta = mod(bh.x - ah.x + .5, 1.0) - .5;
    return hsvToRgb(vec3(fract(ah.x + delta * t), mix(ah.y, bh.y, t), mix(ah.z, bh.z, t)));
}
vec3 palette(float p) {
    p = fract(p);
    if (colorCount <= 1) return color1.rgb;
    if (colorCount == 2) {
        float q=p*2.;
        return q<1.
            ? vividMix(color1.rgb,color2.rgb,smoothstep(0.,1.,q))
            : vividMix(color2.rgb,color1.rgb,smoothstep(0.,1.,q-1.));
    }
    float q=p*3.;
    if(q<1.)return vividMix(color1.rgb,color2.rgb,smoothstep(0.,1.,q));
    if(q<2.)return vividMix(color2.rgb,color3.rgb,smoothstep(0.,1.,q-1.));
    return vividMix(color3.rgb,color1.rgb,smoothstep(0.,1.,q-2.));
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    float lum = max(tex.r, max(tex.g, tex.b));
    float cov = maskSource != 0 ? tex.a : smoothstep(0.005, 0.04, lum);
    // The expensive fracture pattern is generated once into DissolveMask.
    if (dissolveEnabled != 0) cov *= texture(DissolveMask, texCoord0).a;
    if (cov <= 0.0) discard;

    vec3 col;
    if (colorCount > 1) {
        vec2 coords = (gl_FragCoord.xy - location) / rectSize;
        float yc = coords.y * 4.75 + coords.x * 1.35
            + sin(coords.x * 8.0 + yOffset * TWO_PI) * 0.07;
        if (animate != 0 && gradStrength > 0.0) {
            yc = 0.5 - 0.5 * cos(TWO_PI * (coords.y * gradStrength + yOffset));
        }
        col = palette(yc);
        col += mix(NOISE, -NOISE, fract(sin(dot(coords.xy, vec2(12.9898, 78.233))) * 43758.5453));
    } else {
        col = color1.rgb;
    }
    fragColor = vec4(col, cov);
}
