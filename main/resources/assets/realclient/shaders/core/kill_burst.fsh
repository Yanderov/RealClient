#version 330

in vec2 texCoord;
in vec4 vertexColor;
out vec4 fragColor;

void main() {
    float shape = floor(texCoord.x * 0.5);
    vec2 p = (texCoord - vec2(shape * 2.0, 0.0)) * 2.0 - 1.0;
    float r2 = dot(p, p);
    if (shape == 2.0) {
        float edge = min(1.0 + p.y, 0.5 * (1.0 - p.y) - abs(p.x));
        float rim = 1.0 - smoothstep(0.0, max(0.045, fwidth(edge) * 1.25), edge);
        float highlight = pow(max(0.0, 0.5 + 0.5 * p.y), 4.0);
        vec3 facet = vertexColor.rgb * (0.50 + 0.24 * p.y + 0.14 * p.x);
        vec3 shine = mix(vertexColor.rgb, vec3(1.0), 0.65) * (rim * 0.85 + highlight);
        fragColor = vec4((facet + shine) * vertexColor.a, 1.0);
        return;
    }
    vec3 tint = vertexColor.rgb;
    vec3 white = mix(tint, vec3(1.0), 0.7);
    float glow = 0.0;
    float core = 0.0;
    if (shape == 0.0) {
        glow = exp(-5.5 * r2) * (1.0 - smoothstep(0.84, 1.0, max(abs(p.x), abs(p.y))));
    } else if (shape == 5.0 || shape == 6.0) {
        float d = abs(p.x);
        float v = texCoord.y;
        float intensity = shape == 6.0 ? (1.0 - v) * (1.0 - v) : 1.0;
        glow = intensity * exp(-4.2 * d) * (1.0 - smoothstep(0.7, 1.0, d));
        core = intensity * (1.0 - smoothstep(0.015, max(0.12, fwidth(p.x)), d));
    } else if (shape == 7.0) {
        float r = sqrt(r2);
        float d = abs(r - 0.84);
        float aa = max(fwidth(r) * 1.15, 0.012);
        float edgeMask = 1.0 - smoothstep(0.92, 1.0, r);
        core = (1.0 - smoothstep(0.016, 0.016 + aa, d)) * 0.92 * edgeMask;
        glow = exp(-16.0 * d) * edgeMask * 0.85;
    } else if (shape == 8.0) {
        vec2 q = abs(p);
        float sp = exp(-14.0 * q.y) * exp(-2.6 * q.x) + exp(-14.0 * q.x) * exp(-2.6 * q.y);
        float clip = 1.0 - smoothstep(0.82, 1.0, max(q.x, q.y));
        glow = (sp * 0.72 + exp(-10.0 * r2) * 0.85) * clip;
        core = (sp * sp * 0.70 + exp(-28.0 * r2)) * clip;
    } else if (shape == 11.0) {
        float edge = max(abs(p.x), abs(p.y));
        float border = abs(edge - 0.84);
        float aa = max(fwidth(edge) * 1.2, 0.022);
        float inside = 1.0 - smoothstep(0.86, 0.86 + aa, edge);
        float clip = 1.0 - smoothstep(0.95, 1.0, edge);
        core = (1.0 - smoothstep(0.065, 0.065 + aa, border)) * 0.92 * clip;
        glow = (inside * 0.34 + exp(-14.0 * border) * 0.64) * clip;
    } else if (shape == 12.0) {
        float r = sqrt(r2);
        float a = atan(p.y, p.x + 0.00001);
        float idx = floor((a + 3.14159265) / 0.78539816);
        float seg = mod(a + 3.14159265, 0.78539816) - 0.39269908;
        float jag = 0.085 * sin(r * 14.0 + idx * 2.7) + 0.045 * cos(r * 26.0 - idx * 1.9);
        float crackD = abs(seg + jag) * r;
        float reach = 0.62 + 0.30 * fract(sin(idx * 19.37 + 1.3) * 43758.5453);
        float crackMask = smoothstep(0.05, 0.14, r) * (1.0 - smoothstep(reach - 0.14, reach, r));
        float ringD = abs(r - 0.88);
        float edgeMask = 1.0 - smoothstep(0.94, 1.0, r);
        float crackCore = (1.0 - smoothstep(0.008, 0.022, crackD)) * crackMask;
        float crackGlow = exp(-40.0 * crackD) * crackMask;
        float ringCore = (1.0 - smoothstep(0.012, 0.026, ringD)) * 0.72 * edgeMask;
        float ringGlow = exp(-20.0 * ringD) * edgeMask * 0.58;
        core = clamp(crackCore * 0.92 + ringCore + exp(-14.0 * r2) * 0.9, 0.0, 1.0);
        glow = clamp(crackGlow * 0.86 + ringGlow + exp(-5.0 * r2) * 0.56, 0.0, 1.0) * edgeMask;
    }
    fragColor = vec4((tint * glow + white * core) * vertexColor.a, 1.0);
}
