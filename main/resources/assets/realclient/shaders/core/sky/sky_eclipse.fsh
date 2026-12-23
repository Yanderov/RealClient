#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Затмение» — чёрный диск в кольце короны на чернильно-фиолетовом небе.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.10, 0.03, 0.18), vec3(0.02, 0.01, 0.06), t);

    base += vec3(starsField(dir, 0.0035, 4.0));

    vec3 sunDir = normalize(vec3(sin(Time * 0.03), 0.30, cos(Time * 0.03)));
    float d = max(dot(dir, sunDir), 0.0);
    // Корона
    float corona = pow(d, 20.0) * 1.8 + pow(d, 200.0) * 5.0;
    base += vec3(1.0, 0.85, 0.6) * corona;
    // Чёрный диск Луны.
    float disc = smoothstep(0.998, 0.9988, d);
    base = mix(base, vec3(0.0), disc);

    OutColor = vec4(base * Intensity, 1.0);
}
