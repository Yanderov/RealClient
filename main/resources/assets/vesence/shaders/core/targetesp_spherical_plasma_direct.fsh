#version 150

in vec3 ProxyPosition;
in vec3 ProxyNormal;
out vec4 fragColor;

uniform vec3 CameraPosition;
uniform vec3 ThemeColor;
uniform float Opacity;
uniform float Time;
uniform int SampleCount;
uniform int CameraInsideCube;

float noise3D(vec3 x) {
    vec3 p = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float base = dot(p, vec3(17.1, 311.7, 74.7));
    vec4 offsets = vec4(0.0, 17.1, 311.7, 328.8);
    vec4 z0 = fract(sin(base + offsets) * 43758.5453);
    vec4 z1 = fract(sin(base + 74.7 + offsets) * 43758.5453);
    return mix(mix(mix(z0.x, z0.y, f.x), mix(z0.z, z0.w, f.x), f.y),
               mix(mix(z1.x, z1.y, f.x), mix(z1.z, z1.w, f.x), f.y), f.z);
}

float noise(vec3 coord, int seed) {
    float color = 0.0;
    float amount = 1.0;
    float persistence = 1.0;
    float scale = 1.5;
    for (int octave = 0; octave < 6; octave++) {
        color += noise3D(coord * scale + float(seed)) * persistence;
        scale *= 1.65;
        persistence *= 0.5;
        amount += persistence;
    }
    return color / amount;
}

float electricity(vec3 coord, float refinement, int seed) {
    float value = noise(coord, seed);
    value = 1.0 - abs(2.0 * value - 1.0);
    return pow(value, refinement);
}

void main() {
    vec3 rd = normalize(ProxyPosition - CameraPosition);
    float facing = dot(ProxyNormal, rd);
    if (CameraInsideCube == 0) {
        if (facing >= 0.0) discard;
    } else {
        if (facing <= 0.0) discard;
    }
    float b = dot(CameraPosition, rd);
    float c = dot(CameraPosition, CameraPosition) - 1.0;
    float h = b * b - c;
    if (h < 0.0) discard;
    h = sqrt(h);
    float tMin = max(0.0, -b - h);
    float tMax = -b + h;
    if (tMax <= tMin) discard;

    // Hollow sphere: keep only the projected outer shell.  The centre is
    // rejected before any expensive 3D noise work, leaving the target inside
    // completely unobstructed while preserving an animated plasma membrane.
    float chordLength = tMax - tMin;
    float silhouette = smoothstep(0.0, 0.08, chordLength);
    float rim = 1.0 - smoothstep(0.16, 1.72, chordLength);
    // A hollow transparent membrane still has a front surface. Keep it faint
    // in the centre and concentrate almost all opacity on the spherical rim.
    float shellMask = silhouette * mix(0.12, 1.0, rim);

    float dt = chordLength / 64.0;
    float t = tMin;
    vec3 tint = max(ThemeColor, vec3(0.012));
    vec3 baseColor = mix(vec3(0.2, 0.5, 1.0), tint, 0.72);
    vec3 filamentColor = mix(vec3(1.0, 0.4, 0.9), mix(tint, vec3(1.0), 0.28), 0.72);
    vec3 sparkColor = mix(vec3(1.0, 0.9, 0.6), mix(tint, vec3(1.0), 0.62), 0.72);
    vec3 col = vec3(0.0);

    for (int i = 0; i < 10; i++) {
        if (i >= SampleCount) break;
        vec3 pos = CameraPosition + rd * (t + dt * 0.5);
        float d = electricity(pos * 1.8 + vec3(0.0, 0.0, Time * 0.4), 8.0, 0)
                + 1.5 * electricity(pos.yzx * 2.0 + vec3(Time * 0.3), 32.0, 1);
        float d2 = d * d;
        float d3 = d2 * d;
        float d6 = d3 * d3;
        col += (baseColor * d + filamentColor * d3 + sparkColor * d6) * 0.05;
        t += dt;
    }
    col *= 10.0 / float(SampleCount);

    float intensity = max(col.r, max(col.g, col.b));
    float alpha = Opacity * smoothstep(0.001, 0.070, intensity) * shellMask;
    if (alpha < 0.003) discard;
    fragColor = vec4(col, alpha);
}
