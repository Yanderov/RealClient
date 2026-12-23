#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Галактика» — спиральная галактика во всё небо.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec3 base = vec3(0.01, 0.01, 0.04);

    // «Ось» галактики направлена вниз: центр спирали оказывается под
    // игроком, а на небе видны рукава без точки сходимости в зените.
    vec3 d = vec3(dir.x, -dir.y, dir.z);
    vec2 uv = vec2(atan(d.z, d.x), asin(clamp(d.y, -1.0, 1.0)));
    float radius = abs(uv.y);
    float angle = uv.x + Time * 0.05;

    // Спиральные рукава.
    float arms = 0.5 + 0.5 * sin(angle * 4.0 + radius * 8.0);
    float core = exp(-radius * radius * 8.0);
    float disk = exp(-radius * radius * 1.2) * arms;

    vec3 galA = vec3(0.65, 0.40, 1.00);
    vec3 galB = vec3(1.00, 0.75, 0.60);
    base += mix(galA, galB, core) * (core * 1.6 + disk * 0.8);

    // Плотные звёзды.
    base += vec3(starsField(dir, 0.006, 5.0));

    OutColor = vec4(base * Intensity, 1.0);
}
