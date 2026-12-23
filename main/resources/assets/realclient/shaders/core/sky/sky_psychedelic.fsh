#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Психоделика» — кислотные кольца и круги, текучие цвета.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    vec2 uv = skyUV(dir) * 6.0;
    float r = length(uv) - Time * 0.4;
    float a = atan(uv.y, uv.x);

    float rings = sin(r * 6.0 + sin(a * 5.0 + Time) * 2.0);
    rings = abs(rings);
    float mask = pow(1.0 - rings, 3.0);

    vec3 c1 = vec3(1.00, 0.30, 0.85);
    vec3 c2 = vec3(0.20, 1.00, 0.60);
    vec3 c3 = vec3(1.00, 0.85, 0.20);
    vec3 col = mix(c1, c2, 0.5 + 0.5 * sin(a * 3.0 + Time * 0.5));
    col = mix(col, c3, 0.5 + 0.5 * sin(r * 2.0 + Time));

    vec3 base = vec3(0.02) + col * mask * 1.6;
    OutColor = vec4(base * Intensity, 1.0);
}
