#version 150

#moj_import <realclient:sky_common.glsl>

in vec2 TexCoord;
in vec4 FragColor;
out vec4 OutColor;

const vec3 SOURCE_COLOR = vec3(0.0, 0.5882353, 1.0);
const float SOURCE_SCALE = 5.0;

float sourceHash(float n) {
    return fract(sin(n) * 43758.5453123);
}

float sourceNoise(vec3 x) {
    vec3 p = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float n = p.x + p.y * 157.0 + 113.0 * p.z;
    return mix(mix(mix(sourceHash(n + 0.0), sourceHash(n + 1.0), f.x),
                   mix(sourceHash(n + 157.0), sourceHash(n + 158.0), f.x), f.y),
               mix(mix(sourceHash(n + 113.0), sourceHash(n + 114.0), f.x),
                   mix(sourceHash(n + 270.0), sourceHash(n + 271.0), f.x), f.y), f.z);
}

float sourceFbm(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    vec3 shift = vec3(100.0);
    for (int i = 0; i < 4; ++i) {
        v += a * sourceNoise(p);
        p = p * 2.0 + shift;
        a *= 0.5;
    }
    return v;
}

void main() {
    vec3 rayW = worldRay(gl_FragCoord.xy);
    vec2 angles = vec2(atan(rayW.z, rayW.x), rayW.y / (length(rayW.xz) + 1e-5));

    vec3 cloudPos = rayW * SOURCE_SCALE;
    cloudPos.y += Time * 0.12;
    cloudPos.x += Time * 0.06;
    float cloudNoise = sourceFbm(cloudPos);

    vec3 baseBg = SOURCE_COLOR * 0.08;
    vec3 cloudColor = mix(baseBg, SOURCE_COLOR * 0.32, cloudNoise);

    float timeScale = Time * 1.3;
    float strikeInterval = floor(timeScale);
    float strikeTime = fract(timeScale);
    float hasStrike = step(0.3, sourceHash(strikeInterval * 19.45));
    float strikeX = (sourceHash(strikeInterval * 37.89) - 0.5) * 3.14159 * 1.3;

    float flash = 0.0;
    if (hasStrike > 0.5) {
        if (strikeTime < 0.08) flash = strikeTime / 0.08;
        else if (strikeTime < 0.16) flash = 1.0 - (strikeTime - 0.08) / 0.08;
        else if (strikeTime < 0.22) flash = 0.0;
        else if (strikeTime < 0.32) flash = (strikeTime - 0.22) / 0.1;
        else flash = 1.0 - (strikeTime - 0.32) / 0.68;
    }
    flash = clamp(flash, 0.0, 1.0) * (Intensity * 0.01) * 14.0;

    vec3 boltColor = vec3(0.0);
    if (flash > 0.05 && angles.y > -0.3) {
        float boltJagged = (sourceFbm(vec3(angles.y * 3.5, strikeInterval, 0.0)) - 0.5) * 0.7;
        float branch = (sourceFbm(vec3(angles * 5.5, strikeInterval + 2.0)) - 0.5) * 0.3;
        float distToBolt = abs(angles.x - strikeX - boltJagged - branch);
        float core = exp(-180.0 * distToBolt);
        float glow = exp(-18.0 * distToBolt);
        float verticalFade = smoothstep(-0.4, 0.1, angles.y) * smoothstep(3.2, 0.6, angles.y);
        boltColor = vec3(0.92, 0.95, 1.0) * (core * 3.5 + glow * 1.3) * flash * verticalFade;
    }

    vec3 finalColor = cloudColor + SOURCE_COLOR * flash * 0.5 * (1.0 - cloudNoise * 0.6);
    finalColor += boltColor;
    OutColor = vec4(finalColor, 1.0);
}
