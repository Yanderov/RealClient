#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;

out vec4 OutColor;

// «Зима» — пасмурное небо с медленным снегопадом.
void main() {
    vec3 dir = worldRay(gl_FragCoord.xy);

    float t = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 base = mix(vec3(0.85, 0.88, 0.95), vec3(0.55, 0.62, 0.78), t);

    vec2 cuv = skyUV(dir) * 5.0 + vec2(Time * 0.02, Time * 0.005);
    float clouds = fbm(cuv) - 0.4;
    clouds = clamp(clouds * 1.5, 0.0, 1.0);
    base = mix(base, vec3(1.0), clouds * 0.6);

    // Снежинки: плотная сетка хешей, движется вниз.
    vec2 sn = skyUV(dir) * 200.0 + vec2(0.0, Time * 0.5);
    vec2 sni = floor(sn);
    vec2 snf = fract(sn) - 0.5;
    float h = hash12(sni);
    float flake = step(0.985, h) * smoothstep(0.4, 0.0, length(snf));
    base += vec3(1.0) * flake * 0.9;

    OutColor = vec4(base * Intensity, 1.0);
}
