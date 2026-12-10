#version 150

in vec2 texCoord0;
out vec4 fragColor;

uniform sampler2D Sampler0;
uniform sampler2D DissolveMask;
uniform vec2 texelSize;
uniform vec4 color;
uniform vec4 color2;
uniform vec4 color3;
uniform int colorCount;
uniform float radius;
uniform int dissolveEnabled;
uniform float dissolveOpacity;
uniform float dissolveTime;

// Sorted by squared distance. The old nested loop evaluated every point and
// retained the maximum alpha; mathematically that maximum is produced by the
// nearest covered point, so the first hit in this table is exactly equivalent.
const vec2 OFFSETS[96] = vec2[](
    vec2(-1.0, 0.0), vec2(0.0, -1.0), vec2(0.0, 1.0), vec2(1.0, 0.0),
    vec2(-1.0, -1.0), vec2(-1.0, 1.0), vec2(1.0, -1.0), vec2(1.0, 1.0),
    vec2(-2.0, 0.0), vec2(0.0, -2.0), vec2(0.0, 2.0), vec2(2.0, 0.0),
    vec2(-2.0, -1.0), vec2(-2.0, 1.0), vec2(-1.0, -2.0), vec2(-1.0, 2.0),
    vec2(1.0, -2.0), vec2(1.0, 2.0), vec2(2.0, -1.0), vec2(2.0, 1.0),
    vec2(-2.0, -2.0), vec2(-2.0, 2.0), vec2(2.0, -2.0), vec2(2.0, 2.0),
    vec2(-3.0, 0.0), vec2(0.0, -3.0), vec2(0.0, 3.0), vec2(3.0, 0.0),
    vec2(-3.0, -1.0), vec2(-3.0, 1.0), vec2(-1.0, -3.0), vec2(-1.0, 3.0),
    vec2(1.0, -3.0), vec2(1.0, 3.0), vec2(3.0, -1.0), vec2(3.0, 1.0),
    vec2(-3.0, -2.0), vec2(-3.0, 2.0), vec2(-2.0, -3.0), vec2(-2.0, 3.0),
    vec2(2.0, -3.0), vec2(2.0, 3.0), vec2(3.0, -2.0), vec2(3.0, 2.0),
    vec2(-4.0, 0.0), vec2(0.0, -4.0), vec2(0.0, 4.0), vec2(4.0, 0.0),
    vec2(-4.0, -1.0), vec2(-4.0, 1.0), vec2(-1.0, -4.0), vec2(-1.0, 4.0),
    vec2(1.0, -4.0), vec2(1.0, 4.0), vec2(4.0, -1.0), vec2(4.0, 1.0),
    vec2(-3.0, -3.0), vec2(-3.0, 3.0), vec2(3.0, -3.0), vec2(3.0, 3.0),
    vec2(-4.0, -2.0), vec2(-4.0, 2.0), vec2(-2.0, -4.0), vec2(-2.0, 4.0),
    vec2(2.0, -4.0), vec2(2.0, 4.0), vec2(4.0, -2.0), vec2(4.0, 2.0),
    vec2(-5.0, 0.0), vec2(-4.0, -3.0), vec2(-4.0, 3.0), vec2(-3.0, -4.0),
    vec2(-3.0, 4.0), vec2(0.0, -5.0), vec2(0.0, 5.0), vec2(3.0, -4.0),
    vec2(3.0, 4.0), vec2(4.0, -3.0), vec2(4.0, 3.0), vec2(5.0, 0.0),
    vec2(-5.0, -1.0), vec2(-5.0, 1.0), vec2(-1.0, -5.0), vec2(-1.0, 5.0),
    vec2(1.0, -5.0), vec2(1.0, 5.0), vec2(5.0, -1.0), vec2(5.0, 1.0),
    vec2(-5.0, -2.0), vec2(-5.0, 2.0), vec2(-2.0, -5.0), vec2(-2.0, 5.0),
    vec2(2.0, -5.0), vec2(2.0, 5.0), vec2(5.0, -2.0), vec2(5.0, 2.0)
);

float lumAt(vec2 uv) {
    vec4 t = texture(Sampler0, uv);
    return max(t.r, max(t.g, t.b));
}

vec3 rgbToHsv(vec3 c) {
    vec4 K=vec4(0.,-1./3.,2./3.,-1.);
    vec4 p=mix(vec4(c.bg,K.wz),vec4(c.gb,K.xy),step(c.b,c.g));
    vec4 q=mix(vec4(p.xyw,c.r),vec4(c.r,p.yzx),step(p.x,c.r));
    float d=q.x-min(q.w,q.y);
    return vec3(abs(q.z+(q.w-q.y)/(6.*d+1e-10)),d/(q.x+1e-10),q.x);
}
vec3 hsvToRgb(vec3 c){vec3 p=abs(fract(c.xxx+vec3(0.,2./3.,1./3.))*6.-3.);return c.z*mix(vec3(1.),clamp(p-1.,0.,1.),c.y);}
vec3 vividMix(vec3 a,vec3 b,float t){vec3 ah=rgbToHsv(a),bh=rgbToHsv(b);if(ah.y<.035)ah.x=bh.x;if(bh.y<.035)bh.x=ah.x;float d=mod(bh.x-ah.x+.5,1.)-.5;return hsvToRgb(vec3(fract(ah.x+d*t),mix(ah.y,bh.y,t),mix(ah.z,bh.z,t)));}
vec3 palette(float p){p=fract(p);if(colorCount<=1)return color.rgb;if(colorCount==2){float q=p*2.;return q<1.?vividMix(color.rgb,color2.rgb,smoothstep(0.,1.,q)):vividMix(color2.rgb,color.rgb,smoothstep(0.,1.,q-1.));}float q=p*3.;if(q<1.)return vividMix(color.rgb,color2.rgb,smoothstep(0.,1.,q));if(q<2.)return vividMix(color2.rgb,color3.rgb,smoothstep(0.,1.,q-1.));return vividMix(color3.rgb,color.rgb,smoothstep(0.,1.,q-2.));}

void main() {
    if (lumAt(texCoord0) > 0.01) discard;

    float thickness = max(1.0, radius);
    float maxDist = thickness + 0.5;
    float alpha = 0.0;

    // Nearest-first evaluation is pixel-equivalent to max() over the old
    // 11x11 loop and usually needs only one to four texture reads at an edge.
    for (int i = 0; i < 96; ++i) {
        vec2 offsetPx = OFFSETS[i];
        float dist = length(offsetPx);
        if (dist > maxDist) break;
        if (lumAt(texCoord0 + offsetPx * texelSize) > 0.01) {
            alpha = clamp(thickness - dist + 1.0, 0.0, 1.0);
            break;
        }
    }

    if (alpha <= 0.0) discard;
    if (dissolveEnabled != 0) alpha *= texture(DissolveMask, texCoord0).a;
    if (alpha <= 0.0) discard;
    float gradientPosition = texCoord0.y * 4.75 + texCoord0.x * 1.35
        + sin(texCoord0.x * 8.0) * 0.06;
    fragColor = vec4(palette(gradientPosition), color.a * alpha);
}
