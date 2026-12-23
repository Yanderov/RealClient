#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Неон» — киберпанк-небо в розово-лазурных полосах.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec3 base = vec3(0.04, 0.01, 0.10);

    vec2 uv = skyUV(dir);
    float bands = sin(uv.y * 18.0 + Time * 0.6 + sin(uv.x * 4.0 + Time * 0.3) * 1.5);
    bands = abs(bands);
    float glow = pow(1.0 - bands, 8.0);

    vec3 colA = vec3(1.00, 0.20, 0.85);
    vec3 colB = vec3(0.20, 0.95, 1.00);
    vec3 col = mix(colA, colB, 0.5 + 0.5 * sin(Time * 0.4 + uv.x * 6.0));
    base += col * glow * 1.4;

    // Сетка уходящего пола в высокой части — ощущение синтвейв-горизонта.
    float horiz = smoothstep(0.0, 0.05, abs(dir.y));
    float gridY = fract(uv.y * 30.0 + Time * 0.5);
    float gridX = fract(uv.x * 30.0);
    float grid = smoothstep(0.96, 1.0, gridY) + smoothstep(0.96, 1.0, gridX);
    base += vec3(1.0, 0.4, 0.9) * grid * 0.4 * (1.0 - horiz);

    OutColor = vec4(base * Intensity, 1.0);
}
