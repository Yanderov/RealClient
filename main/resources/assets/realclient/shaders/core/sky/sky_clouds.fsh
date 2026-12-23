#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Облака» — пасмурное небо в плотных кучевых облаках.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.55, 0.60, 0.68), vec3(0.30, 0.36, 0.45), t);

    vec2 cuv = skyUV(dir) * 5.0 + vec2(Time * 0.04, Time * 0.01);
    float c1 = fbm(cuv);
    float c2 = fbm(cuv * 2.3 + 17.0);
    float clouds = clamp((c1 - 0.35) * 1.7 + c2 * 0.25, 0.0, 1.0);
    clouds *= smoothstep(-0.05, 0.4, dir.y);

    vec3 cloudCol = mix(vec3(0.40, 0.42, 0.50), vec3(0.95, 0.95, 0.97), clouds);
    base = mix(base, cloudCol, clouds);

    OutColor = vec4(base * Intensity, 1.0);
}
