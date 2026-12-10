#version 150

in vec2 TexCoord;
out vec4 OutColor;

uniform sampler2D TrailSampler;
uniform sampler2D BlurSampler;
uniform sampler2D MaskSampler;

layout(std140) uniform CompositeData {
    vec4 opacityBrightnessTimeLift;
    vec4 themeWaves;
    vec4 controls;
    vec4 shape;
    vec4 themeControls;
};

float edgeNoise(vec2 p, float time) {
    return sin(p.y * 46.0 + time * 5.0) * 0.5 + sin(p.y * 91.0 - time * 3.7) * 0.25;
}

vec3 unpremul(vec4 c) {
    return c.rgb / max(c.a, 1e-3);
}

void main() {
    float uOpacity = opacityBrightnessTimeLift.x;
    float uBrightness = opacityBrightnessTimeLift.y;
    float uTime = opacityBrightnessTimeLift.z;
    float uLift = opacityBrightnessTimeLift.w;
    vec3 uColor = themeWaves.rgb;
    float uWaves = themeWaves.w;
    float uDistortion = controls.x;
    float smearHand = step(0.5, controls.y);
    float styleSharp = step(0.5, controls.z);
    bool tintFromItem = controls.w > 0.5;
    float uHeight = shape.x;
    float uSharpness = shape.y;
    float uSmearStrength = shape.z;
    float uInnerFill = shape.w;
    float uThemeStrength = themeControls.x;

    float lift = clamp(uLift, 0.0, 1.0);
    float waves = clamp(uWaves, 0.0, 1.0);
    float distortion = clamp(uDistortion, 0.0, 1.0);
    float height = clamp(uHeight, 0.0, 1.0);
    float sharpness = clamp(uSharpness, 0.0, 1.0);
    float smearStrength = clamp(uSmearStrength, 0.0, 1.0);
    float innerFill = clamp(uInnerFill, 0.0, 1.0);
    float themeStrength = clamp(uThemeStrength, 0.0, 1.0);

    float waveX = sin(TexCoord.y * (20.0 + styleSharp * 20.0) + uTime * (3.8 + styleSharp * 1.6)) * waves * (0.014 + styleSharp * 0.013);
    waveX += edgeNoise(TexCoord, uTime) * distortion * (0.008 + styleSharp * 0.008);
    vec2 liftedUv = TexCoord - vec2(waveX, lift * (0.020 + height * 0.090 + styleSharp * 0.040));
    vec2 sharpUv = TexCoord - vec2(waveX * (1.20 + sharpness * 1.25 + styleSharp * 0.35), lift * (0.030 + height * 0.130 + sharpness * 0.045 + styleSharp * 0.050));

    vec4 trail = texture(TrailSampler, TexCoord);
    vec4 liftedTrail = texture(TrailSampler, clamp(liftedUv, vec2(0.0), vec2(1.0)));
    vec4 blur = texture(BlurSampler, TexCoord);
    vec4 liftedBlur = texture(BlurSampler, clamp(liftedUv, vec2(0.0), vec2(1.0)));
    vec4 sharpBlur = texture(BlurSampler, clamp(sharpUv, vec2(0.0), vec2(1.0)));
    // ShaderHands' shared mask stores coverage in RGB; alpha is always 1.
    float currentMask = texture(MaskSampler, TexCoord).r;

    float outsideCurrentHand = mix(1.0 - smoothstep(0.015, 0.24, currentMask), 1.0, smearHand);
    float insideSmear = currentMask * smearHand;
    float softHalo = clamp(max(blur.a * (0.45 + smearHand * smearStrength * 0.45), liftedBlur.a * (0.85 + height * 0.65 + lift * 0.35 + styleSharp * 0.25)) * outsideCurrentHand, 0.0, 1.0);
    float sharpPower = mix(1.15, 3.75 + styleSharp * 0.85, sharpness);
    float sharpHalo = clamp(pow(sharpBlur.a, sharpPower) * outsideCurrentHand * (0.55 + sharpness * 1.15 + distortion * 0.55 + styleSharp * 0.35), 0.0, 1.0);
    float trailMask = clamp(max(trail.a * (0.20 + smearHand * smearStrength * 0.62), liftedTrail.a * (0.35 + height * 0.35 + smearHand * smearStrength * 0.35)) * outsideCurrentHand, 0.0, 1.0);

    vec3 color;
    if (tintFromItem) {
        vec3 trailColor = unpremul(trail);
        vec3 liftedTrailColor = unpremul(liftedTrail);
        vec3 blurColor = unpremul(blur);
        vec3 liftedBlurColor = unpremul(liftedBlur);
        vec3 sharpColor = unpremul(sharpBlur);
        vec3 highlight = vec3(1.0);
        blurColor = mix(blurColor, highlight, smoothstep(0.55, 0.95, blur.a) * 0.18);
        sharpColor = mix(sharpColor, highlight, smoothstep(0.45, 0.92, sharpBlur.a) * 0.28);
        color  = blurColor * (0.88 + styleSharp * 0.10) * softHalo;
        color += sharpColor * (0.90 + lift * 0.25 + styleSharp * 0.30) * sharpHalo;
        color += liftedTrailColor * (0.22 + smearHand * smearStrength * 0.72) * trailMask;
        color += trailColor * insideSmear * innerFill * (0.55 + styleSharp * 0.25);
    } else {
        vec3 theme = clamp(uColor, vec3(0.0), vec3(1.0));
        vec3 palePink = vec3(1.00, 0.58, 0.68);
        vec3 warmWhite = vec3(1.00, 0.90, 0.72);
        vec3 peach = vec3(1.00, 0.70, 0.55);
        vec3 themeHighlight = mix(theme, vec3(1.0), 0.34);
        vec3 themeWarm = mix(theme, vec3(1.0, 0.70, 0.48), 0.12);
        vec3 themeStrong = mix(palePink, theme, themeStrength);
        vec3 themeLight = mix(warmWhite, themeHighlight, themeStrength);
        vec3 themeOuter = mix(peach, themeWarm, themeStrength);
        color = themeOuter * softHalo * (0.88 + styleSharp * 0.10);
        color += themeStrong * sharpHalo * (0.90 + lift * 0.25 + styleSharp * 0.30);
        color += themeLight * trailMask * (0.22 + smearHand * smearStrength * 0.72);
        color += themeStrong * insideSmear * innerFill * (0.55 + styleSharp * 0.25);
    }
    color *= clamp(uBrightness, 0.0, 2.2);
    float alpha = clamp(max(softHalo * 0.62, max(sharpHalo * (0.58 + sharpness * 0.38 + styleSharp * 0.10), max(trailMask * (0.18 + smearHand * smearStrength * 0.40), insideSmear * innerFill * 0.34))) * uOpacity, 0.0, 1.0);
    OutColor = vec4(color, alpha);
}
