#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Луна» — полная луна над звёздным небом.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.02, 0.04, 0.10), vec3(0.01, 0.02, 0.06), t);

    base += vec3(starsField(dir, 0.0035, 3.5));

    // Луна
    vec3 moonDir = normalize(vec3(sin(Time * 0.02), 0.45, cos(Time * 0.02)));
    float d = max(dot(dir, moonDir), 0.0);
    float disc = smoothstep(0.998, 0.9994, d);
    float halo = pow(d, 80.0);

    // Кратеры через шум поверх диска.
    vec3 surfaceUV = dir - moonDir * dot(dir, moonDir);
    float crater = fbm(surfaceUV.xz * 30.0);
    vec3 moonCol = mix(vec3(0.85, 0.85, 0.78), vec3(0.95, 0.95, 0.92), crater);

    base += moonCol * disc * 4.0;
    base += vec3(0.8, 0.85, 1.0) * halo * 0.4;

    OutColor = vec4(base * Intensity, 1.0);
}
