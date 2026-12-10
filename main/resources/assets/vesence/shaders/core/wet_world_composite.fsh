#version 150

in vec2 uv;
out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D ReflectionSampler;

void main() {
    vec4 scene = texture(SceneSampler, uv);
    // small average over neighbours: smooths the half-resolution trace (premultiplied by its own strength)
    vec2 texel = 1.0 / vec2(textureSize(ReflectionSampler, 0));
    vec4 centre = texture(ReflectionSampler, uv);
    vec3 weighted = centre.rgb * centre.a * 2.0;
    float strength = centre.a * 2.0;
    for (int i = 0; i < 8; i++) {
        float angle = 0.785398 * float(i);
        float radius = (i % 2 == 0) ? 1.5 : 2.5;
        vec4 near = texture(ReflectionSampler, uv + vec2(cos(angle), sin(angle)) * radius * texel);
        weighted += near.rgb * near.a;
        strength += near.a;
    }
    vec4 reflection = vec4(strength > 0.0001 ? weighted / strength : centre.rgb, strength / 10.0);
    fragColor = vec4(mix(scene.rgb, reflection.rgb, clamp(reflection.a, 0.0, 0.92)), scene.a);
}
