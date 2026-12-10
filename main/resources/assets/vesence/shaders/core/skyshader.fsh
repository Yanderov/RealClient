#version 150

uniform vec2 resolution;
uniform float time;
uniform float alpha;
uniform float yaw;
uniform float pitch;
uniform float focal;
uniform vec3 clientColor;

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * vec3(.1031, .1030, .0973));
    p += dot(p, p.yzx + 21.21);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec3(1.0, 0.0, 0.0));
    float c = hash(i + vec3(0.0, 1.0, 0.0));
    float d = hash(i + vec3(1.0, 1.0, 0.0));
    float e = hash(i + vec3(0.0, 0.0, 1.0));
    float g = hash(i + vec3(1.0, 0.0, 1.0));
    float h = hash(i + vec3(0.0, 1.0, 1.0));
    float j = hash(i + vec3(1.0, 1.0, 1.0));
    return mix(mix(mix(a, b, f.x), mix(c, d, f.x), f.y),
               mix(mix(e, g, f.x), mix(h, j, f.x), f.y), f.z);
}

// Многооктавный fractal brownian motion для качественных облаков/туманности.
float fbm(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 6; i++) {
        v += a * noise(p);
        p = p * 2.02 + vec3(1.7, 9.2, 3.3);
        a *= 0.5;
    }
    return v;
}

void main() {
    vec2 uv = gl_FragCoord.xy / resolution.xy;
    vec2 p = uv - 0.5;
    // Коррекция по аспекту: вертикальный FOV — эталон, поэтому масштабируем X.
    p.x *= resolution.x / resolution.y;

    // Точная реконструкция направления взгляда (pinhole model).
    vec3 rdResource = normalize(vec3(p, focal));
    float angY = radians(yaw + 180.0);
    float angP = radians(pitch);
    float cy = cos(angY), sy = sin(angY), cp = cos(angP), sp = sin(angP);

    vec3 rd;
    float y1 = rdResource.y * cp - rdResource.z * sp;
    float z1 = rdResource.y * sp + rdResource.z * cp;
    rd.x = rdResource.x * cy + z1 * sy;
    rd.z = -rdResource.x * sy + z1 * cy;
    rd.y = y1;

    // Элевация по реальному направлению взгляда — распределяет контент
    // по углу, а не по экрану. Это убирает "сжатие" неба снизу.
    float elevation = rd.y;
    float t = time * 0.02;

    // Туманность в купольных координатах: делим на (elevation) чтобы получить
    // равномерную проекцию на небесной полусфере без искажений у горизонта.
    float horizonFade = smoothstep(-0.05, 0.35, elevation);
    vec3 domePos = rd / max(abs(elevation) + 0.25, 0.25);

    float n1 = fbm(domePos * 1.2 + t * 0.35);
    vec3 q = vec3(fbm(rd * 1.5 + t), fbm(rd * 1.5 + 1.25), fbm(rd * 1.5 - t));
    float n2 = fbm(domePos * 2.6 + q * 1.1 + t);

    vec3 base = clientColor;
    vec3 cDeep = mix(base * 0.08, vec3(0.0, 0.0, 0.08), 0.5);
    vec3 cMain = base;
    vec3 cLight = mix(base, vec3(1.0), 0.65);

    float density = mix(n1, n2, 0.6);
    // Плотность туманности плавно спадает к горизонту — избегаем плоского
    // "сжатого" вида и даём глубину купола.
    density *= mix(0.35, 1.0, horizonFade);

    vec3 col = mix(cDeep, cMain, density);
    col = mix(col, cLight, pow(density, 4.0));
    col += cLight * pow(clamp(n2, 0.0, 1.0), 8.0) * 2.0;

    // Звёздное мерцание в верхней части неба.
    float stars = pow(hash(floor(rd * 260.0)), 42.0) * horizonFade;
    col += vec3(1.0) * stars * (0.6 + 0.4 * sin(time * 2.0 + hash(floor(rd * 260.0)) * 40.0));

    col += hash(vec3(gl_FragCoord.xy, time)) * 0.01;

    float finalAlpha = smoothstep(0.08, 0.62, density) * 0.8 * alpha;

    fragColor = vec4(col * finalAlpha, finalAlpha);
}
