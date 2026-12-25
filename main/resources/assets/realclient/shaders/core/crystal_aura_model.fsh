#version 330

uniform sampler2D Sampler0;

in vec2 texCoord;
in vec4 vertexColor;
in vec3 viewPosition;

out vec4 fragColor;

void main() {
    vec4 sampled = texture(Sampler0, texCoord);
    if (sampled.a < 0.1) discard;
    vec3 derivative = cross(dFdx(viewPosition), dFdy(viewPosition));
    vec3 normal = derivative / max(length(derivative), 0.00001);
    vec3 eye = -viewPosition / max(length(viewPosition), 0.00001);
    float facing = abs(dot(normal, eye));
    float fresnel = pow(1.0 - clamp(facing, 0.0, 1.0), 2.0);
    float facet = abs(dot(normal, normalize(vec3(0.4, 0.8, 0.6))));
    float pearl = 0.5 + 0.5 * sin(normal.x * 3.8 + normal.y * 2.4 + facing * 4.0);
    vec3 color = mix(vec3(0.76, 0.34, 1.0), vec3(0.94, 0.64, 1.0), pearl);
    color = mix(color, mix(vertexColor.rgb, vec3(1.0), 0.5), fresnel * 0.4);
    float relief = dot(sampled.rgb, vec3(0.2126, 0.7152, 0.0722));
    color *= 0.92 + 0.05 * facet + 0.03 * relief;
    color = mix(color, vec3(0.92, 0.76, 1.0), fresnel * 0.65);
    fragColor = vec4(color, 1.0);
}
