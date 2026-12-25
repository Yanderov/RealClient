#version 330

uniform sampler2D MaskSampler;

layout(std140) uniform CrystalAuraGlow {
    vec4 Glow;
    vec4 Params;
    vec2 Size;
};

in vec2 TexCoord;
out vec4 fragColor;

const int SAMPLES = 32;
const float GOLDEN = 2.39996323;

float crystalAt(vec2 uv) {
    return texture(MaskSampler, uv).a;
}

void main() {
    vec2 texel = 1.0 / max(Size, vec2(1.0));
    vec4 body = texture(MaskSampler, TexCoord);
    float self = body.a;
    float radius = Params.y;
    float time = Params.x;

    float wide = 0.0;
    float wideWeight = 0.0;
    float tight = 0.0;
    for (int i = 0; i < SAMPLES; i++) {
        float f = (float(i) + 0.5) / float(SAMPLES);
        float r = sqrt(f);
        float a = float(i) * GOLDEN;
        vec2 dir = vec2(cos(a), sin(a)) * r * texel;
        float weight = exp(-f * 3.4);
        wide += crystalAt(TexCoord + dir * radius) * weight;
        wideWeight += weight;
        tight += crystalAt(TexCoord + dir * radius * 0.22);
    }
    wide /= wideWeight;
    tight /= float(SAMPLES);

    if (wide <= 0.002 && self <= 0.002) discard;

    float pulse = 0.94 + 0.06 * sin(time * 2.0);
    vec3 accent = mix(Glow.rgb, vec3(0.88, 0.48, 1.0),
            0.5 + 0.5 * sin(time * 0.85 + TexCoord.y * 3.0));
    vec3 hot = mix(accent, vec3(0.92, 0.76, 1.0), 0.72);
    float outside = 1.0 - self;

    float halo = pow(wide, 0.65) * outside * 0.65 * pulse;
    float rim = clamp(tight * outside * 3.5, 0.0, 1.0) * 0.98;
    float edge = clamp((1.0 - tight) * 2.2, 0.0, 1.0) * self;
    float band = 0.5 + 0.5 * sin(TexCoord.y * 18.0 - TexCoord.x * 9.0 - time * 1.8);
    float shine = pow(band, 14.0) * 0.35;
    vec3 surface = mix(body.rgb, hot, clamp(edge * 0.5 + shine, 0.0, 0.75));
    float surfaceAlpha = self * 0.95;
    float weight = surfaceAlpha + rim + halo;
    if (weight <= 0.002) discard;
    vec3 color = (surface * surfaceAlpha + hot * rim + accent * halo) / weight;
    float coverage = 1.0 - (1.0 - surfaceAlpha) * (1.0 - rim) * (1.0 - halo);
    float alpha = coverage * clamp(Glow.w, 0.0, 1.0);
    fragColor = vec4(color * alpha, alpha);
}
