#version 150
in vec2 texCoord0;
out vec4 fragColor;
uniform float time;
uniform vec2 resolution;
uniform float alpha;
uniform int mode;
uniform vec3 themeColorA;
uniform vec3 themeColorB;
uniform vec3 themeColorC;
uniform int themeColorCount;

vec3 rgbToHsv(vec3 c){vec4 K=vec4(0.,-1./3.,2./3.,-1.);vec4 p=mix(vec4(c.bg,K.wz),vec4(c.gb,K.xy),step(c.b,c.g));vec4 q=mix(vec4(p.xyw,c.r),vec4(c.r,p.yzx),step(p.x,c.r));float d=q.x-min(q.w,q.y);return vec3(abs(q.z+(q.w-q.y)/(6.*d+1e-10)),d/(q.x+1e-10),q.x);}
vec3 hsvToRgb(vec3 c){vec3 p=abs(fract(c.xxx+vec3(0.,2./3.,1./3.))*6.-3.);return c.z*mix(vec3(1.),clamp(p-1.,0.,1.),c.y);}
vec3 vividMix(vec3 a,vec3 b,float t){vec3 ah=rgbToHsv(a),bh=rgbToHsv(b);if(ah.y<.035)ah.x=bh.x;if(bh.y<.035)bh.x=ah.x;float d=mod(bh.x-ah.x+.5,1.)-.5;return hsvToRgb(vec3(fract(ah.x+d*t),mix(ah.y,bh.y,t),mix(ah.z,bh.z,t)));}
vec3 themeGradient(){float p=clamp(texCoord0.x+sin(texCoord0.y*7.+time*.3)*.07,0.,1.);if(themeColorCount<=1)return themeColorA;if(themeColorCount==2)return vividMix(themeColorA,themeColorB,smoothstep(0.,1.,p));if(p<.5)return vividMix(themeColorA,themeColorB,smoothstep(0.,1.,p*2.));return vividMix(themeColorB,themeColorC,smoothstep(0.,1.,p*2.-1.));}

// Direct GLSL 1.50 port of Wave 1.5 BlockOverlay's Cloud / Rainbow / Water / Ocean effects.
mat3 cm=mat3(0.00,0.80,0.60,-0.80,0.36,-0.48,-0.60,-0.48,0.64);
float hash(float n){return fract(sin(n)*43758.5453);}
float cnoise(vec3 x){vec3 p=floor(x),f=fract(x);f=f*f*(3.0-2.0*f);float n=p.x+p.y*57.0+113.0*p.z;return mix(mix(mix(hash(n),hash(n+1.0),f.x),mix(hash(n+57.0),hash(n+58.0),f.x),f.y),mix(mix(hash(n+113.0),hash(n+114.0),f.x),mix(hash(n+170.0),hash(n+171.0),f.x),f.y),f.z);}
float cfbm(vec3 p){float f=.5*cnoise(p);p=cm*p*2.02;f+=.25*cnoise(p);p=cm*p*2.03;f+=.125*cnoise(p);return f;}
float scene(vec3 p){return .1-length(p)*.05+cfbm(p*.3);}
mat3 cam(vec3 ro,vec3 ta){vec3 cw=normalize(ta-ro),cp=vec3(0.,1.,0.),cu=cross(cw,cp),cv=cross(cu,cw);return mat3(cu,cv,cw);}
vec4 cloud(){vec2 fc=texCoord0*resolution,uv=(fc*2.-resolution)/min(resolution.x,resolution.y),mo=vec2(time*.1,cos(time*.25)*3.);vec3 ta=vec3(0.,1.,0.),ro=25.*normalize(vec3(cos(2.75-3.*mo.x),.7-(mo.y-1.),sin(2.75-3.*mo.x))),dir=cam(ro,ta)*normalize(vec3(uv,1.3)),p=ro;float T=1.;vec4 color=vec4(0.);for(int i=0;i<64;i++){float d=scene(p);if(d>0.){float tmp=d/64.;T*=1.-tmp*100.;if(T<=.01)break;color+=vec4(1.)*(50.*tmp*T);}p+=dir*(40./64.);}color.rgb+=mix(vec3(.3,.1,.8),vec3(.7,.7,1.),1.-(uv.y+1.)*.5);return vec4(color.rgb,clamp(max(color.a,.8)*alpha,0.,1.));}

float cosRange(float amt,float range,float minimum){return((1.+cos(radians(amt)))*.5)*range+minimum;}
vec4 rainbow(){const int zoom=40;const float brightness=.975;float t=time*1.25;vec2 fc=texCoord0*resolution,uv=fc/resolution,p=(2.*fc-resolution)/max(resolution.x,resolution.y);float ct=cosRange(t*5.,3.,1.1),xb=cosRange(t*.2,5.,5.),yb=cosRange(t*.1,10.,5.),fs=cosRange(t*15.5,1.25,.5);for(int i=1;i<zoom;i++){float fi=float(i);vec2 np=p;np.x+=.25/fi*sin(fi*p.y+t*cos(ct)*.5/20.+.005*fi)*fs+xb;np.y+=.25/fi*sin(fi*p.x+t*ct*.3/40.+.03*float(i+15))*fs+yb;p=np;}vec3 col=vec3(.5*sin(3.*p.x)+.5,.5*sin(3.*p.y)+.5,sin(p.x+p.y))*brightness;float vig=(1.-5.*(uv.y-.5)*(uv.y-.5))*(1.-5.*(uv.x-.5)*(uv.x-.5)),ex=((col.x+col.y+col.z)/4.)*1.5*vig;return vec4(col,clamp(max(ex,.65)*alpha,0.,1.));}

float wrand(vec2 n){return fract(sin(dot(n,vec2(12.9898,4.1414)))*43758.5453);}
float wnoise(vec2 p){vec2 ip=floor(p),u=fract(p);u=u*u*(3.-2.*u);return mix(mix(wrand(ip),wrand(ip+vec2(1.,0.)),u.x),mix(wrand(ip+vec2(0.,1.)),wrand(ip+vec2(1.,1.)),u.x),u.y)*mix(mix(wrand(ip),wrand(ip+vec2(1.,0.)),u.x),mix(wrand(ip+vec2(0.,1.)),wrand(ip+vec2(1.,1.)),u.x),u.y);}
const mat2 wm=mat2(.8,-.6,.6,.8);
float wfbm(vec2 p){float f=.5*wnoise(p);p=wm*p*2.02;f+=.25*wnoise(p);p=wm*p*2.03;f+=.125*wnoise(p);p=wm*p*2.01;f+=.0625*wnoise(p);return f/.769;}
vec4 water(){vec2 uv=texCoord0*4.5,q=vec2(wfbm(uv)),r=vec2(wfbm(uv+4.*q+vec2(1.7,9.2)));r+=time*.15;float d=wfbm(uv+1.760*r);return vec4(vec3(d*1.2,.25+d*.35,d*3.5),clamp(.35+d*.65,0.,1.)*alpha);}

vec4 ocean(){float t=time*.5+23.;vec2 p=mod(texCoord0*6.28318530718,6.28318530718)-250.,i=p;float c=1.;for(int n=0;n<5;n++){float ft=t*(1.-3.5/float(n+1));i=p+vec2(cos(ft-i.x)+sin(ft+i.y),sin(ft-i.y)+cos(ft+i.x));c+=1./length(vec2(p.x/(sin(i.x+ft)/.005),p.y/(cos(i.y+ft)/.005)));}c/=5.;c=1.17-pow(c,1.4);vec3 colour=clamp(vec3(pow(abs(c),8.))+vec3(0.,.35,.5),0.,1.);return vec4(colour,alpha);}
void main(){vec4 effect;if(mode==0)effect=cloud();else if(mode==1)effect=rainbow();else if(mode==2)effect=water();else effect=ocean();float light=dot(effect.rgb,vec3(.299,.587,.114));effect.rgb=mix(effect.rgb,themeGradient()*(.35+light),.82);fragColor=effect;}
