#version 150

in vec2 TexCoord;
out vec4 OutColor;

uniform sampler2D PreviousSampler;
uniform sampler2D CurrentSampler;
layout(std140) uniform AccumData {
    vec4 persistenceTimeLiftWaves;
    vec4 controls;
};

void main() {
    float uPersistence = persistenceTimeLiftWaves.x;
    float uTime = persistenceTimeLiftWaves.y;
    float uLift = persistenceTimeLiftWaves.z;
    float uWaves = persistenceTimeLiftWaves.w;
    float uDistortion = controls.x;
    float uHeight = controls.y;
    float styleSharp = step(0.5, controls.z);

    float lift = clamp(uLift, 0.0, 1.0);
    float waves = clamp(uWaves, 0.0, 1.0);
    float distortion = clamp(uDistortion, 0.0, 1.0);
    float height = clamp(uHeight, 0.0, 1.0);

    float wavePhase = TexCoord.y * (24.0 + styleSharp * 20.0) + uTime * (4.2 + styleSharp * 1.7);
    float waveX = sin(wavePhase) * waves * (0.012 + styleSharp * 0.010);
    waveX += sin(TexCoord.y * (49.0 + styleSharp * 35.0) - uTime * 2.8) * distortion * (0.006 + styleSharp * 0.006);

    vec2 previousUv = TexCoord - vec2(waveX, lift * (0.006 + height * 0.020 + styleSharp * 0.010));
    vec4 previous = texture(PreviousSampler, clamp(previousUv, vec2(0.0), vec2(1.0)));
    vec4 current = texture(CurrentSampler, TexCoord);

    float memory = clamp(uPersistence, 0.80, 0.995);
    vec4 accumulated = mix(current, previous, memory) * 0.996;
    accumulated.rgb *= 1.0 + lift * (0.08 + styleSharp * 0.08) + waves * (0.04 + styleSharp * 0.04);
    accumulated = max(accumulated, current * (0.84 - styleSharp * 0.08));
    OutColor = vec4(min(accumulated.rgb, vec3(2.2)), clamp(accumulated.a, 0.0, 1.0));
}
