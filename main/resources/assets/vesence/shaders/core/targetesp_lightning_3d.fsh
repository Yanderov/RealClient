#version 330

#define S smoothstep
#define PI 3.141596

layout(std140) uniform Globals {
    ivec3 CameraBlockPos; vec3 CameraOffset; vec2 ScreenSize;
    float GlintAlpha; float GameTime; int MenuBlurRadius; int UseRgss;
};
in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

vec2 hash(vec2 p) {
    p = vec2(dot(p, vec2(127.1, 311.7)), dot(p, vec2(269.5, 183.3)));
    return -1.0 + 2.0 * fract(sin(p) * 43758.5453123);
}
float noise(vec2 p) {
    const float K1 = 0.366025404, K2 = 0.211324865;
    vec2 i = floor(p + (p.x + p.y) * K1), a = p - i + (i.x + i.y) * K2;
    vec2 o = a.x > a.y ? vec2(1, 0) : vec2(0, 1);
    vec2 b = a - o + K2, c = a - 1.0 + 2.0 * K2;
    vec3 h = max(0.5 - vec3(dot(a,a), dot(b,b), dot(c,c)), 0.0);
    vec3 n = h*h*h*h * vec3(dot(a,hash(i)), dot(b,hash(i+o)), dot(c,hash(i+1.0)));
    return dot(n, vec3(70.0));
}
float fbm(vec2 p) {
    float a = .5, n = 0.0;
    for (int i=0;i<5;i++) { n += a*noise(p); p*=2.0; a*=.5; }
    return n;
}

void main() {
    float seed = floor(texCoord0.x * .5) + 1.0;
    float u = clamp(texCoord0.x - floor(texCoord0.x*.5)*2.0, 0.0, 1.0);
    float v = texCoord0.y * 2.0 - 1.0;
    float phase = vertexColor.a;
    float time = GameTime * 185.0 + seed * .173;
    float reveal = S(.01,.31,phase);
    float growth = 1.0-S(reveal-.025,reveal+.018,u);
    float fade = 1.0-S(.66,.995,phase);
    if (growth * fade < .002) discard;
    vec2 p = vec2(u*2.0-1.0, v);
    float n = .5*(fbm(p*vec2(4.6,2.15)+vec2(sin(time*.72)*.20,seed*.07))
                  +fbm(p*vec2(4.6,2.15)-vec2(sin(time*.72)*.20,seed*.05)));
    float power = (sin(2.7*time+.35*sin(4.1*time))*.17
                  +sin(6.2*time+seed*.11)*.045);
    float center = n*(1.0-S(0.0,1.2,abs(p.x)))*power*sin(PI*u)*.14;
    float d = abs(v+center);
    float size = clamp(1.0+.045*sin(time*.91+seed)+.022*noise(vec2(u*6.2+time*.035,seed*.21)),.92,1.09);
    float core = clamp(pow((.0215*size)/max(d,.0015),2.15),0.0,1.0);
    float inner = exp(-d*18.0), outer = exp(-d*7.1), halo = exp(-d*3.15);
    float irregular = noise(vec2(time*.31 + seed*.013, seed*.37));
    float pulse = S(-.52,.86,sin(3.4*time+sin(1.7*time+seed)*.48));
    float flicker = clamp(.93 + pulse*.09 + irregular*.025, .87, 1.055);
    float visible = growth*fade*flicker;
    if ((core+inner*.34+outer*.13+halo*.025)*visible < .0035) discard;
    vec3 base = max(vertexColor.rgb,vec3(0.0));
    float energy = max(base.r,max(base.g,base.b));
    vec3 hot = mix(base,vec3(energy),.72);
    vec3 whiteCore = mix(hot,vec3(energy),.82);
    vec3 color = (base*(halo*.16+outer*.62)
                 +hot*inner*1.18
                 +whiteCore*core*2.55)*visible;
    float alpha = clamp((halo*.026+outer*.125+inner*.36+core*.94)*visible,0.0,1.0);
    fragColor=vec4(color,alpha);
}
