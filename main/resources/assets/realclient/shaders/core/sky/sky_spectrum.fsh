#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Спектр» — равномерный спектральный градиент через всё небо.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec2 uv = skyUV(dir);
    float h = fract(uv.x + Time * 0.04);
    vec3 col = 0.5 + 0.5 * cos(6.2831 * (vec3(0.0, 0.33, 0.66) + h));
    col *= 0.4 + 0.6 * (uv.y * 0.5 + 0.5);

    OutColor = vec4(col * Intensity, 1.0);
}
