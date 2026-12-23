#version 330 core
#extension GL_ARB_separate_shader_objects : require

#include <silentrot:stable_noise.glsl>

layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 finalColor;

uniform sampler2D MaskSampler;

layout(std140) uniform ChamsStyle {
    vec4 ChamsColor;
    vec4 ChamsParams;
};

float hash21(vec2 value) {
    return silentrotHash(value);
}

vec2 hash22(vec2 value) {
    return silentrotHash2(value);
}

float noise(vec2 value) {
    vec2 cell = floor(value);
    vec2 local = fract(value);
    local = local * local * (3.0 - 2.0 * local);
    return mix(
        mix(hash21(cell), hash21(cell + vec2(1.0, 0.0)), local.x),
        mix(hash21(cell + vec2(0.0, 1.0)), hash21(cell + vec2(1.0)), local.x),
        local.y
    );
}

// Distance to the nearest and second nearest Voronoi seed; their difference is small on cell borders.
vec2 voronoi(vec2 position, float time) {
    vec2 cell = floor(position);
    vec2 local = fract(position);
    float first = 8.0, second = 8.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 offset = vec2(float(x), float(y));
            vec2 seed = hash22(cell + offset);
            // Seeds breathe slowly so the crust keeps shifting.
            seed = 0.5 + 0.4 * sin(time * 0.6 + 6.2831 * seed);
            float d = length(offset + seed - local);
            if (d < first) { second = first; first = d; }
            else if (d < second) { second = d; }
        }
    }
    return vec2(first, second);
}

// Cooling crust broken into plates, with molten light pulsing through the cracks between them.
void main() {
    float mask = texture(MaskSampler, uv).a;
    if (mask < 0.01) {
        discard;
    }
    float time = ChamsParams.x;
    vec2 position = uv * vec2(7.0, 12.0);
    // The whole crust creeps downwards like a slow flow.
    position.y += time * 0.12;
    position += (vec2(noise(position * 0.7 + time * 0.05), noise(position * 0.7 + 9.0)) - 0.5) * 0.35;

    vec2 cells = voronoi(position, time);
    float crack = 1.0 - smoothstep(0.0, 0.16, cells.y - cells.x);
    crack = pow(crack, 1.6);
    // Heat travels along the cracks in pulses.
    float pulse = 0.55 + 0.45 * sin(time * 2.2 - cells.x * 9.0 + noise(position * 2.0) * 6.0);
    // Plates glow from below where they are thin.
    float ember = pow(noise(position * 1.6 - vec2(0.0, time * 0.3)), 3.0);

    vec3 hot = ChamsColor.rgb;
    vec3 white = min(hot * 0.6 + vec3(1.0, 0.92, 0.75), vec3(1.0));
    vec3 crust = hot * 0.08 + vec3(0.03, 0.02, 0.02);
    vec3 color = crust;
    color += hot * ember * 0.45;
    color += mix(hot, white, pow(crack, 3.0) * pulse * 0.5) * crack * (0.6 + 0.6 * pulse);

    finalColor = vec4(
        clamp(color, 0.0, 1.0),
        clamp(mask * ChamsColor.a, 0.0, 1.0)
    );
}
