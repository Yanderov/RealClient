#version 150
in vec2 uv;
out vec4 fragColor;
uniform sampler2D DepthSampler;
layout(std140) uniform SnowFrameData {
    mat4 InvProjection;
    mat4 InvView;
    vec4 ScreenTime; // framebuffer width, height, far distance, animation time
    vec4 CameraPos; // world position; w = snow elapsed seconds + 1
    vec4 SnowScale; // angular size of one framebuffer pixel
    vec4 WinterParams; // enabled, reserved, density, speed
};
layout(std140) uniform SnowUniforms {
    vec4 SnowLook; // size, size variation, opacity, shape (mixed/crystal/fluffy)
    vec4 SnowMotion; // wind speed, direction radians, gusts, flutter
    vec4 SnowDetail; // rotation speed, softness, near defocus, draw distance
    vec4 SnowTint; // RGB tint, quality (1/2/3)
};
vec3 snowRight,snowUp;
vec3 positionAt(vec2 coord,float depth) {
    vec4 p=InvProjection*vec4(coord*2-1,depth*2-1,1);
    return p.xyz/max(abs(p.w),0.00001);
}
// Stable, non-trigonometric cell randomness; snow does not shimmer as the camera moves.
vec3 snowRandom(vec3 cell) {
    vec3 p=fract(cell*vec3(.1031,.1030,.0973));
    p+=dot(p,p.yxz+33.33);
    return fract((p.xxy+p.yxx)*p.zyx);
}
float twigDistance(vec2 p,vec2 a,vec2 b) {
    vec2 direction=b-a;
    return length(p-a-direction*clamp(dot(p-a,direction)/dot(direction,direction),0.0,1.0));
}
float crystalDistance(vec2 p,vec3 seed) {
    float radial=length(p);
    float sector=mod(atan(p.y,p.x)+.5235988,1.0471976)-.5235988;
    vec2 folded=vec2(cos(sector),abs(sin(sector)))*radial;
    float width=mix(.025,.045,seed.x);
    float trunk=twigDistance(folded,vec2(0.0),vec2(.94,0.0))-width*(1.0-.45*radial);
    float branches=twigDistance(folded,vec2(.28,0.0),vec2(.49,.19)) - width*.80;
    branches=min(branches,twigDistance(folded,vec2(.50,0.0),vec2(.73,.20+seed.y*.04))-width*.70);
    branches=min(branches,twigDistance(folded,vec2(.72,0.0),vec2(.88,.12))-width*.60);
    return min(min(trunk,branches),radial-.115);
}
float snowFlake(vec3 ray,vec3 center,float radius,float sceneDist,vec3 seed,float time) {
    vec3 delta=center-CameraPos.xyz;
    float t=dot(delta,ray);
    if(t<.3 || t>sceneDist || t>SnowDetail.w)return 0.0;
    vec3 offset=delta-ray*t;
    float distanceSquared=dot(offset,offset);
    float footprint=t*abs(SnowScale.x);
    float filteredRadius=max(radius,footprint*.65);
    if(distanceSquared>filteredRadius*filteredRadius)return 0.0;
    float kind=SnowLook.w<.5 ? step(.62,seed.y):SnowLook.w>1.5 ? 1.0:0.0;
    float fine=1.0-smoothstep(.05,1.0,distanceSquared/(filteredRadius*filteredRadius));
    float resolved=smoothstep(1.25,3.5,radius/max(footprint,.0001));
    float shape=fine*mix(.48,.72,kind);
    // Only pixels with visible branches need trigonometry and twig distances.
    if(resolved>.001) {
    vec2 q=vec2(dot(offset,snowRight),dot(offset,snowUp))/radius;
    float angle=seed.x*6.2831853+time*SnowDetail.x*mix(.35,1.15,seed.y)*(seed.z>.5?1.0:-1.0);
    float c=cos(angle),s=sin(angle);
    q=mat2(c,-s,s,c)*q;
    // Independent spin and gentle tumbling change the projected shape of each crystal.
    q.y/=mix(.67,1.0,.5+.5*sin(angle*.71+seed.z*19.0));
    float nearBlur=SnowDetail.z*(1.0-smoothstep(.6,2.4,t));
    float aa=max(.012,footprint/radius*.52)+SnowDetail.y*.065+nearBlur*.18;
    float detailed;
    // kind is always 0 or 1; the discarded shape cannot affect the result.
    if(kind<.5)detailed=1.0-smoothstep(-aa,aa,crystalDistance(q,seed));
    else {
        float polar=atan(q.y,q.x);
        float outline=.78+.10*sin(polar*5.0+seed.y*13.0)+.06*sin(polar*7.0+seed.z*9.0);
        detailed=1.0-smoothstep(-aa-.10,aa+.10,length(q)-outline);
    }
    // Subpixel branches become their integrated coverage instead of flickering stars.
    shape=mix(shape,detailed,resolved);
    }
    float coverage=min(1.0,radius*radius/(filteredRadius*filteredRadius));
    float fade=smoothstep(.3,.9,t)*(1.0-smoothstep(SnowDetail.w*.65,SnowDetail.w,t));
    fade*=smoothstep(0.0,.25,sceneDist-t);
    return shape*coverage*fade*SnowLook.z*mix(.82,1.0,seed.z);
}
float snowField(vec3 ray,float sceneDist,float spacing,float seed,float fallSpeed,float radius) {
    float time=(CameraPos.w-1.0)*WinterParams.w;
    vec2 windAxis=vec2(cos(SnowMotion.y),sin(SnowMotion.y));
    vec2 across=vec2(-windAxis.y,windAxis.x);
    // The integrated gust has bounded speed, including during long sessions.
    vec2 wind=windAxis*SnowMotion.x*time+SnowMotion.x*SnowMotion.z
            *(windAxis*1.7*sin(time*.19)+across*.8*sin(time*.13+.8));
    vec3 displacement=vec3(wind.x,-time*fallSpeed,wind.y);
    vec3 origin=(CameraPos.xyz-displacement)/spacing;
    vec3 direction=ray/spacing;
    vec3 cell=floor(origin);
    vec3 stepDir=sign(direction);
    vec3 invDir=1.0/max(abs(direction),vec3(1.0e-6));
    vec3 nextBoundary=(stepDir*(cell-origin)+stepDir*.5+.5)*invDir;
    // A parallel axis must never win traversal when the camera is exactly on a cell edge.
    if(abs(direction.x)<1.0e-6)nextBoundary.x=1.0e9;
    if(abs(direction.y)<1.0e-6)nextBoundary.y=1.0e9;
    if(abs(direction.z)<1.0e-6)nextBoundary.z=1.0e9;
    float density=clamp(.34*WinterParams.z,0.0,.85);
    float limit=min(sceneDist,SnowDetail.w),cellT=0.0,alpha=0.0;
    vec3 swaySin=sin(time*vec3(.91,.67,.79));
    vec3 swayCos=cos(time*vec3(.91,.67,.79));
    // Like rain, visit only cells crossed by the view ray. The moving 3D grid
    // keeps every flake continuous, with real parallax instead of camera-facing layers.
    int steps=SnowTint.w<1.5 ? 48:SnowTint.w<2.5 ? 80:112;
    for(int i=0;i<112;i++) {
        if(i>=steps)break;
        if(cellT>limit || alpha>.95)break;
        vec3 key=mod(cell,1024.0)+vec3(seed);
        vec3 random=snowRandom(key);
        if(random.x<density) {
            vec3 jitter=snowRandom(key+17.7)*.40+.30;
            vec2 phase=normalize(random.yz*2.0-1.0+vec2(.0001));
            vec3 flutter=(swaySin*phase.x+swayCos*phase.y)*vec3(.055,.018,.055)*SnowMotion.w;
            vec3 center=(cell+jitter+flutter)*spacing+displacement;
            float size=min(spacing*.17,radius*SnowLook.x*mix(1.0,mix(.55,1.5,random.z),SnowLook.y));
            float flake=snowFlake(ray,center,size,sceneDist,random,time);
            alpha+=(1.0-alpha)*flake;
        }
        if(nextBoundary.x<=nextBoundary.y && nextBoundary.x<=nextBoundary.z) {
            cellT=nextBoundary.x;nextBoundary.x+=invDir.x;cell.x+=stepDir.x;
        } else if(nextBoundary.y<=nextBoundary.z) {
            cellT=nextBoundary.y;nextBoundary.y+=invDir.y;cell.y+=stepDir.y;
        } else {
            cellT=nextBoundary.z;nextBoundary.z+=invDir.z;cell.z+=stepDir.z;
        }
    }
    return alpha;
}
float renderSnow(vec3 ray,float sceneDist) {
    float nearby=snowField(ray,sceneDist,SnowTint.w<1.5 ? 1.9:1.4,11.3,1.55,.060);
    if(SnowTint.w<1.5)return nearby;
    float fine=snowField(ray,sceneDist,1.9,43.1,1.20,.034);
    float alpha=1.0-(1.0-nearby)*(1.0-fine);
    if(SnowTint.w>2.5)alpha=1.0-(1.0-alpha)*(1.0-snowField(ray,sceneDist,2.6,71.9,.95,.044));
    return alpha;
}
void main() {
    if(WinterParams.x<.5 || CameraPos.w<.5) { fragColor=vec4(0.0);return; }
    float depth=texture(DepthSampler,uv).r;
    vec3 point=positionAt(uv,depth>=0.99998 ? 0.99998:depth);
    float sceneDist=depth>=0.99998 ? ScreenTime.z:length(point);
    snowRight=normalize(mat3(InvView)*vec3(1.0,0.0,0.0));
    snowUp=normalize(mat3(InvView)*vec3(0.0,1.0,0.0));
    float snow=renderSnow(normalize(mat3(InvView)*point),sceneDist);
    // Nearby flakes are composited after atmosphere blur and haze.
    fragColor=vec4(SnowTint.rgb,snow);
}
