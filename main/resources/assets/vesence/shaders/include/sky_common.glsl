// Общий хелпер для всех шейдеров неба (порт Relevant sky_common).
// В 1.21.11 core-пайплайн требует UBO вместо plain uniform, поэтому все
// параметры упакованы в std140-блок SkyData, а старые имена (Resolution,
// Time, Intensity, CamYaw, CamPitch, Fov) заданы через #define — тела
// самих шейдеров неба не меняются.

layout(std140) uniform SkyData {
    vec4 ResTime;   // xy = Resolution, z = Time, w = Intensity
    vec4 CamFov;    // x = CamYaw, y = CamPitch, z = Fov, w = pad
    vec4 FogData;   // xyz = fog color, w = fog blend (0 = выкл)
};

#define Resolution ResTime.xy
#define Time ResTime.z
#define Intensity ResTime.w
#define CamYaw CamFov.x
#define CamPitch CamFov.y
#define Fov CamFov.z
#define FogColor FogData.rgb
#define FogBlend FogData.w

vec3 worldRay(vec2 fragCoord) {
    vec2 sp = (fragCoord / Resolution) * 2.0 - 1.0;
    float aspect = Resolution.x / max(Resolution.y, 1.0);
    float tanV = tan(radians(max(Fov, 1.0)) * 0.5);

    float yaw = radians(CamYaw);
    float pitch = radians(CamPitch);
    float cy = cos(yaw);
    float sy = sin(yaw);
    float cp = cos(pitch);
    float sp_pitch = sin(pitch);

    vec3 forward = vec3(-sy * cp, -sp_pitch, cy * cp);
    vec3 right   = vec3(-cy,       0.0,     -sy);
    vec3 up      = cross(right, forward);

    vec3 ray = forward
             + sp.x * tanV * aspect * right
             + sp.y * tanV          * up;
    return normalize(ray);
}

float hash11(float x) { return fract(sin(x * 12.9898) * 43758.5453); }
float hash12(vec2 p)  { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
vec2  hash22(vec2 p)  {
    p = vec2(dot(p, vec2(127.1, 311.7)), dot(p, vec2(269.5, 183.3)));
    return -1.0 + 2.0 * fract(sin(p) * 43758.5453);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash12(i + vec2(0.0, 0.0)), hash12(i + vec2(1.0, 0.0)), u.x),
               mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 5; i++) {
        v += amp * vnoise(p);
        p *= 2.02;
        amp *= 0.5;
    }
    return v;
}

float starsField(vec3 dir, float density, float twinkleSpeed) {
    // Звёзды отключены по запросу — во всех шейдерах неба возвращаем 0.
    return 0.0;
}

vec2 skyUV(vec3 dir) {
    float denom = 1.0 + clamp(dir.y, -0.95, 1.0);
    return dir.xz / denom;
}
