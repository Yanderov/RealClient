#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Плазма» — текучий шар плазмы во всё небо.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec2 uv = skyUV(dir) * 6.0;
    float v = sin(uv.x + Time * 0.6) +
              sin(uv.y + Time * 0.5) +
              sin(uv.x + uv.y + Time * 0.3) +
              sin(length(uv) * 2.0 - Time);
    v *= 0.25;

    vec3 c1 = vec3(1.00, 0.20, 0.90);
    vec3 c2 = vec3(0.20, 0.50, 1.00);
    vec3 c3 = vec3(1.00, 0.85, 0.20);
    vec3 col = mix(c1, c2, 0.5 + 0.5 * sin(v * 3.0));
    col = mix(col, c3, 0.5 + 0.5 * cos(v * 5.0 + Time * 0.4));

    OutColor = vec4(col * Intensity, 1.0);
}
