#version 150

in vec2 TexCoord;
out vec4 OutColor;

uniform sampler2D MaskSampler;
uniform sampler2D SceneSampler;

layout(std140) uniform CurrentData {
    vec4 sizeTimeBrightness;
    vec4 themeOpacity;
    vec4 controls;
    vec4 flags;
};

void main() {
    // ShaderHands' shared mask stores coverage in RGB; alpha is always 1.
    float mask = texture(MaskSampler, TexCoord).r;
    if (mask < 0.01) discard;

    float uTime = sizeTimeBrightness.z;
    float uBrightness = sizeTimeBrightness.w;
    vec3 uColor = themeOpacity.rgb;
    float uOpacity = themeOpacity.a;
    float uDistortion = controls.x;
    float uLift = controls.y;
    float uWaves = controls.z;
    float uThemeStrength = controls.w;
    float styleSharp = step(0.5, flags.x);
    bool tintFromItem = flags.y > 0.5;

    float waves = clamp(uWaves, 0.0, 1.0);
    float distortion = clamp(uDistortion, 0.0, 1.0);
    vec2 drift = vec2(
        sin(uTime * (1.4 + styleSharp * 1.2) + TexCoord.y * (16.0 + styleSharp * 18.0)) * waves * (0.0025 + styleSharp * 0.0025),
        cos(uTime * (1.1 + styleSharp * 0.9) + TexCoord.x * 11.0) * distortion * (0.0025 + styleSharp * 0.0020)
    );
    vec4 source = texture(SceneSampler, clamp(TexCoord + drift, vec2(0.0), vec2(1.0)));
    float luma = dot(source.rgb, vec3(0.299, 0.587, 0.114));

    float wavePulse = 1.0 + sin(TexCoord.y * (24.0 + styleSharp * 18.0) + uTime * (5.0 + styleSharp * 2.0)) * waves * (0.11 + styleSharp * 0.11);
    float liftBoost = 1.0 + clamp(uLift, 0.0, 1.0) * (0.08 + styleSharp * 0.10);
    float alpha = clamp(mask * uOpacity * wavePulse * liftBoost, 0.0, 1.0);

    if (tintFromItem) {
        vec3 itemColor = source.rgb;
        float maxC = max(itemColor.r, max(itemColor.g, itemColor.b));
        vec3 normalized = itemColor / max(maxC, 1e-3);
        vec3 tint = mix(vec3(1.0), normalized, smoothstep(0.04, 0.22, maxC));
        OutColor = vec4(tint * alpha, alpha);
        return;
    }

    vec3 theme = clamp(uColor, vec3(0.0), vec3(1.0));
    vec3 palePink = vec3(1.00, 0.62, 0.70);
    vec3 warmWhite = vec3(1.00, 0.94, 0.78);
    vec3 peach = vec3(1.00, 0.76, 0.60);
    float themeStrength = clamp(uThemeStrength, 0.0, 1.0);
    // At 1.0 the effect is fully based on the active RealClient theme while
    // retaining brighter/lighter fire layers. At 0.0 it is Relevant's palette.
    vec3 themeLight = mix(theme, vec3(1.0), 0.34);
    vec3 themeWarm = mix(theme, vec3(1.0, 0.72, 0.50), 0.12);
    vec3 themedPink = mix(palePink, theme, themeStrength);
    vec3 themedWhite = mix(warmWhite, themeLight, themeStrength);
    vec3 themedPeach = mix(peach, themeWarm, themeStrength);
    vec3 tint = mix(themedPink, themedWhite, smoothstep(0.18, 0.88, luma));
    tint = mix(tint, themedPeach, smoothstep(0.25, 0.95, source.r - source.b + 0.18) * 0.28);
    vec3 color = tint * max(uBrightness, 0.0) * 0.92;
    OutColor = vec4(min(color, vec3(1.0)), alpha);
}
