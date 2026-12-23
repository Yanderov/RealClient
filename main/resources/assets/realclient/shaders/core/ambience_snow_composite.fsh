#version 150

in vec2 uv;
out vec4 fragColor;

uniform sampler2D SceneSampler;
uniform sampler2D SnowSampler;

void main() {
    vec4 scene = texture(SceneSampler, uv);
    vec4 snow = texture(SnowSampler, uv);
    fragColor = vec4(mix(scene.rgb, snow.rgb, clamp(snow.a, 0.0, 1.0)), scene.a);
}
