#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Кровавая луна» — багровая полная луна над тёмно-красным небом.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.20, 0.02, 0.05), vec3(0.05, 0.0, 0.02), t);

    vec2 cuv = skyUV(dir) * 5.0 + vec2(Time * 0.04, Time * 0.02);
    float clouds = fbm(cuv) - 0.45;
    clouds = clamp(clouds * 1.4, 0.0, 1.0) * smoothstep(0.05, 0.5, dir.y);
    base = mix(base, vec3(0.30, 0.05, 0.05), clouds * 0.7);

    vec3 moonDir = normalize(vec3(sin(Time * 0.02), 0.40, cos(Time * 0.02)));
    float d = max(dot(dir, moonDir), 0.0);
    float disc = smoothstep(0.998, 0.9994, d);
    float halo = pow(d, 80.0);
    vec3 moonCol = mix(vec3(0.70, 0.10, 0.10), vec3(1.0, 0.45, 0.30), fbm(dir.xz * 30.0));
    base += moonCol * disc * 4.0;
    base += vec3(0.95, 0.20, 0.10) * halo * 0.6;

    base += vec3(0.6, 0.4, 0.4) * starsField(dir, 0.002, 3.0);

    OutColor = vec4(base * Intensity, 1.0);
}
