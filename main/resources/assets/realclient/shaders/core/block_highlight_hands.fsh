#version 150

in vec2 TexCoord;
out vec4 OutColor;
uniform sampler2D MaskSampler;

layout(std140) uniform BlockHandsData {
    vec4 resolutionTimeAlpha;
    vec4 themeMode; // color A, effect mode
    vec4 themeB;    // color B, palette size
    vec4 themeC;
    vec4 appearance;
    vec4 dynamics;
    vec4 edges;
};

vec3 rgbToHsv(vec3 c) {
    vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
    vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
    vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
    float d = q.x - min(q.w, q.y);
    return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + 1e-10)), d / (q.x + 1e-10), q.x);
}

vec3 hsvToRgb(vec3 c) {
    vec3 p = abs(fract(c.xxx + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
    return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}

vec3 vividMix(vec3 a, vec3 b, float t) {
    vec3 ah = rgbToHsv(a), bh = rgbToHsv(b);
    if (ah.y < .035) ah.x = bh.x;
    if (bh.y < .035) bh.x = ah.x;
    float delta = mod(bh.x - ah.x + .5, 1.0) - .5;
    return hsvToRgb(vec3(fract(ah.x + delta * t), mix(ah.y, bh.y, t), mix(ah.z, bh.z, t)));
}

vec3 paletteCycle(float p) {
    p=fract(p);
    if (themeB.w < 1.5) return themeMode.rgb;
    if (themeB.w < 2.5) {
        float q=p*2.;
        return q<1.
            ? vividMix(themeMode.rgb,themeB.rgb,smoothstep(0.,1.,q))
            : vividMix(themeB.rgb,themeMode.rgb,smoothstep(0.,1.,q-1.));
    }
    float q=p*3.;
    if(q<1.)return vividMix(themeMode.rgb,themeB.rgb,smoothstep(0.,1.,q));
    if(q<2.)return vividMix(themeB.rgb,themeC.rgb,smoothstep(0.,1.,q-1.));
    return vividMix(themeC.rgb,themeMode.rgb,smoothstep(0.,1.,q-2.));
}

vec3 themeGradient(vec2 uv, float time) {
    if(themeB.w<1.5)return themeMode.rgb;

    float warp=sin(uv.y*5.2+time*.29)*.105
        +sin(uv.x*6.4-time*.21)*.075
        +sin((uv.x-uv.y)*8.+time*.16)*.045;
    float p=fract(uv.x*2.55+uv.y*1.10+warp);

    // Wide seven-tap palette convolution: every visible point contains a
    // substantial contribution from the neighbouring two/three theme colours.
    vec3 mixed=paletteCycle(p)*.24;
    mixed+=paletteCycle(p-.075)*.19;
    mixed+=paletteCycle(p+.075)*.19;
    mixed+=paletteCycle(p-.155)*.135;
    mixed+=paletteCycle(p+.155)*.135;
    mixed+=paletteCycle(p-.245)*.05;
    mixed+=paletteCycle(p+.245)*.05;

    vec3 hsv=rgbToHsv(mixed);
    hsv.y=clamp(hsv.y*1.38+.10,0.,1.);
    hsv.z=clamp(hsv.z*1.10+.025,0.,1.);
    return hsvToRgb(hsv);
}

mat3 cm = mat3(0.00,0.80,0.60,-0.80,0.36,-0.48,-0.60,-0.48,0.64);
float hash(float n) { return fract(sin(n) * 43758.5453); }
float cnoise(vec3 x) {
    vec3 p=floor(x),f=fract(x); f=f*f*(3.0-2.0*f);
    float n=p.x+p.y*57.0+113.0*p.z;
    return mix(mix(mix(hash(n),hash(n+1.0),f.x),mix(hash(n+57.0),hash(n+58.0),f.x),f.y),
               mix(mix(hash(n+113.0),hash(n+114.0),f.x),mix(hash(n+170.0),hash(n+171.0),f.x),f.y),f.z);
}
float cfbm(vec3 p) { float f=.5*cnoise(p);p=cm*p*2.02;f+=.25*cnoise(p);p=cm*p*2.03;f+=.125*cnoise(p);return f; }
float scene(vec3 p,float detail,float distortion) { return .1-length(p)*.05+cfbm(p*.3*detail+sin(p.yzx*.13)*(distortion-1.)*.25); }
mat3 cam(vec3 ro,vec3 ta) { vec3 cw=normalize(ta-ro),cp=vec3(0.,1.,0.),cu=cross(cw,cp),cv=cross(cu,cw);return mat3(cu,cv,cw); }

vec4 cloud(vec2 uv,vec2 resolution,float time,float alpha,float detail,float distortion) {
    vec2 fc=uv*resolution,p=(fc*2.-resolution)/min(resolution.x,resolution.y);
    vec2 mo=vec2(time*.1*(.65+distortion*.35),cos(time*.25)*3.);
    vec3 ta=vec3(0.,1.,0.),ro=25.*normalize(vec3(cos(2.75-3.*mo.x),.7-(mo.y-1.),sin(2.75-3.*mo.x)));
    vec3 dir=cam(ro,ta)*normalize(vec3(p,1.3)),pos=ro; float transmission=1.; vec4 color=vec4(0.);
    for(int i=0;i<64;i++){float d=scene(pos,detail,distortion);if(d>0.){float tmp=d/64.;transmission*=1.-tmp*(80.+distortion*20.);if(transmission<=.01)break;color+=vec4(1.)*(50.*tmp*transmission);}pos+=dir*(40./64.);}
    color.rgb+=mix(vec3(.3,.1,.8),vec3(.7,.7,1.),1.-(p.y+1.)*.5);
    return vec4(color.rgb,clamp(max(color.a,.8)*alpha,0.,1.));
}

float cosRange(float amt,float range,float minimum){return((1.+cos(radians(amt)))*.5)*range+minimum;}
vec4 rainbow(vec2 uv,vec2 resolution,float time,float alpha,float detail,float distortion) {
    const int zoom=40; const float baseBrightness=.975; float t=time*1.25;
    vec2 fc=uv*resolution,nuv=fc/resolution,p=(2.*fc-resolution)/max(resolution.x,resolution.y)*detail;
    float ct=cosRange(t*5.,3.,1.1),xb=cosRange(t*.2,5.,5.),yb=cosRange(t*.1,10.,5.),fs=cosRange(t*15.5,1.25,.5)*distortion;
    for(int i=1;i<zoom;i++){float fi=float(i);vec2 np=p;np.x+=.25/fi*sin(fi*p.y+t*cos(ct)*.5/20.+.005*fi)*fs+xb;np.y+=.25/fi*sin(fi*p.x+t*ct*.3/40.+.03*float(i+15))*fs+yb;p=np;}
    vec3 col=vec3(.5*sin(3.*p.x)+.5,.5*sin(3.*p.y)+.5,sin(p.x+p.y))*baseBrightness;
    float vig=(1.-5.*(nuv.y-.5)*(nuv.y-.5))*(1.-5.*(nuv.x-.5)*(nuv.x-.5)),ex=((col.x+col.y+col.z)/4.)*1.5*vig;
    return vec4(col,clamp(max(ex,.65)*alpha,0.,1.));
}

float wrand(vec2 n){return fract(sin(dot(n,vec2(12.9898,4.1414)))*43758.5453);}
float wnoise(vec2 p){vec2 ip=floor(p),u=fract(p);u=u*u*(3.-2.*u);float n=mix(mix(wrand(ip),wrand(ip+vec2(1.,0.)),u.x),mix(wrand(ip+vec2(0.,1.)),wrand(ip+vec2(1.,1.)),u.x),u.y);return n*n;}
const mat2 wm=mat2(.8,-.6,.6,.8);
float wfbm(vec2 p){float f=.5*wnoise(p);p=wm*p*2.02;f+=.25*wnoise(p);p=wm*p*2.03;f+=.125*wnoise(p);p=wm*p*2.01;f+=.0625*wnoise(p);return f/.769;}
vec4 water(vec2 uv,float time,float alpha,float detail,float distortion){vec2 p=uv*4.5*detail,q=vec2(wfbm(p)),r=vec2(wfbm(p+4.*q*distortion+vec2(1.7,9.2)));r+=time*.15;float d=wfbm(p+1.760*r*distortion);return vec4(vec3(d*1.2,.25+d*.35,d*3.5),clamp(.35+d*.65,0.,1.)*alpha);}

vec4 ocean(vec2 uv,float time,float alpha,float detail,float distortion){float t=time*.5+23.;vec2 p=mod(uv*6.28318530718*detail,6.28318530718)-250.,i=p;float c=1.;float bend=.005*max(.05,distortion);for(int n=0;n<5;n++){float ft=t*(1.-3.5/float(n+1));i=p+vec2(cos(ft-i.x)+sin(ft+i.y),sin(ft-i.y)+cos(ft+i.x))*distortion;c+=1./length(vec2(p.x/(sin(i.x+ft)/bend),p.y/(cos(i.y+ft)/bend)));}c/=5.;c=1.17-pow(c,1.4);vec3 colour=clamp(vec3(pow(abs(c),8.))+vec3(0.,.35,.5),0.,1.);return vec4(colour,alpha);}

vec4 defaultGradient(vec2 uv,float time,float alpha,vec3 theme,float pulseAmount) {
    float pulse=sin(time*2.0*3.14159265*.35)*.5+.5;
    float top=mix(1.,30./255.,pulse),bottom=mix(30./255.,1.,pulse);
    float wave=1.+sin((uv.x+uv.y)*8.+time*2.)*pulseAmount*.22;
    return vec4(theme,clamp(mix(bottom,top,clamp(uv.y,0.,1.))*alpha*wave,0.,1.));
}

void maskData(vec2 uv,vec2 texel,float softness,out float coverage,out float edge) {
    float radius=max(1.,softness);
    vec2 dx=vec2(texel.x*radius,0.),dy=vec2(0.,texel.y*radius);
    float center=texture(MaskSampler,uv).r;
    float x1=texture(MaskSampler,clamp(uv+dx,vec2(0.),vec2(1.))).r;
    float x2=texture(MaskSampler,clamp(uv-dx,vec2(0.),vec2(1.))).r;
    float y1=texture(MaskSampler,clamp(uv+dy,vec2(0.),vec2(1.))).r;
    float y2=texture(MaskSampler,clamp(uv-dy,vec2(0.),vec2(1.))).r;
    float nearMask=max(center,max(max(x1,x2),max(y1,y2)));
    float average=(center*4.+x1+x2+y1+y2)/8.;
    coverage=mix(center,average,clamp(softness/3.,0.,1.));
    edge=max(nearMask-center,0.);
}

void main() {
    vec2 resolution=max(resolutionTimeAlpha.xy,vec2(1.));
    float time=resolutionTimeAlpha.z*appearance.x;
    float alpha=resolutionTimeAlpha.w;
    float scale=appearance.y,brightness=appearance.z,saturation=appearance.w;
    float contrast=dynamics.x,distortion=dynamics.y,detail=dynamics.z,themeStrength=dynamics.w;
    float softness=edges.x,edgeGlowStrength=edges.y,pulseAmount=edges.z;
    bool useTheme=edges.w>.5;
    float coverage,edge; maskData(TexCoord,1./resolution,softness,coverage,edge);
    float finalMask=max(coverage,edge*clamp(edgeGlowStrength,0.,2.));
    if(finalMask<=.001)discard;

    vec2 patternUv=(TexCoord-.5)*scale+.5;
    // Palette scale is intentionally independent from the procedural texture
    // scale, otherwise high detail turns the mixed colour into narrow bands.
    vec3 theme=themeGradient(TexCoord,time);
    int mode=int(themeMode.w+.5);
    vec4 effect;
    if(mode==0)effect=defaultGradient(patternUv,time,alpha,theme,pulseAmount);
    else if(mode==1)effect=cloud(patternUv,resolution,time,alpha,detail,distortion);
    else if(mode==2)effect=rainbow(patternUv,resolution,time,alpha,detail,distortion);
    else if(mode==3)effect=water(patternUv,time,alpha,detail,distortion);
    else effect=ocean(patternUv,time,alpha,detail,distortion);

    if(mode!=0&&useTheme){
        float light=clamp(dot(effect.rgb,vec3(.299,.587,.114)),0.,1.);
        vec3 stronglyThemed=theme*mix(.52,1.22,smoothstep(0.,1.,light));
        // Keep the procedural relief, but force its hue to be the fully mixed
        // theme palette even when the old Theme Strength value was low.
        float strongThemeStrength=max(clamp(themeStrength,0.,1.),.90);
        effect.rgb=mix(effect.rgb,stronglyThemed,strongThemeStrength);
    }
    float luma=dot(effect.rgb,vec3(.299,.587,.114));
    effect.rgb=mix(vec3(luma),effect.rgb,saturation);
    effect.rgb=(effect.rgb-.5)*contrast+.5;
    float pulse=1.+sin(time*2.)*pulseAmount*.25;
    effect.rgb=max(effect.rgb,vec3(0.))*brightness*pulse;
    vec3 glowColor=useTheme?theme:max(effect.rgb,vec3(.001));
    effect.rgb+=glowColor*edge*edgeGlowStrength*(.65+brightness*.35);
    effect.a=clamp(max(effect.a*coverage,edge*edgeGlowStrength*alpha)*pulse,0.,1.);
    if(effect.a<=.001)discard;
    OutColor=effect;
}
