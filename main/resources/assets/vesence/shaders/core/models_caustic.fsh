#version 150

in vec2 texCoord0;
out vec4 fragColor;

uniform sampler2D Sampler0;

layout(std140) uniform ShaderFogData {
    vec2 uResolution;
    vec2 uCameraDir;
    vec3 uColor;
    float uTime;
    float uAlpha;
    float uSpeed;
    float uScale;
    float uIntensity;
    float uFov;
};

#define MAX_ITER 4

vec3 itemMaskPosition() {
    vec2 resolution = max(uResolution, vec2(1.0));
    vec2 screen = gl_FragCoord.xy / resolution - 0.5;
    screen.x *= resolution.x / resolution.y;
    return normalize(vec3(screen * 2.0, 1.0));
}

void main() {
    vec4 texColor = texture(Sampler0, texCoord0);
    if (texColor.a < 0.1) {
        discard;
    }

    vec3 p = itemMaskPosition() * uScale;
    vec3 i = p;
    float c = 1.0;
    float inten = uIntensity;

    for (int n = 0; n < MAX_ITER; n++) {
        float t = uTime * uSpeed * (1.0 - (3.0 / float(n + 1)));
        i = p + vec3(
            cos(t - i.x) + sin(t + i.y),
            sin(t - i.y) + cos(t + i.z),
            cos(t - i.z) + sin(t + i.x)
        );
        c += 1.0 / length(vec3(
            p.x / (sin(i.x + t) / inten),
            p.y / (cos(i.y + t) / inten),
            p.z / (sin(i.z + t) / inten)
        ));
    }

    c /= float(MAX_ITER);
    c = 1.5 - sqrt(c);
    float brightness = c * c * c * c;

    vec3 color = uColor * brightness * 1.5 + uColor * 0.2;

    fragColor = vec4(color, uAlpha * texColor.a);
}
