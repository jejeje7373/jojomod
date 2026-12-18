#version 330

// The nine five-sided rings of each book-edge-light.js stroke. Positions and radii are world blocks.
layout(std140) uniform CloverBookAura {
    mat4 ClipFromWorld;
    mat4 WorldFromClip;
    mat4 Back;
    mat4 Front;
    mat4 Leaves[8];
    vec4 LeafMin;
    vec4 LeafMax;
    vec4 Controls;
    vec4 View;
    vec4 EdgeBeats;
    vec4 RayEye;
};

out vec3 radial;
out float heat;
flat out vec3 cameraAxis;
flat out float strength;
flat out int element;

const float PI = 3.14159265359;
const vec3 UP = vec3(0, 1, 0);
struct Cover { vec3 ht, ft, fb, centre, fore, top, normal; float width, height, total; };
struct Ring { vec3 p, ref; float radius, taper, hot; };

vec3 unit(vec3 p) {
    float n = dot(p,p);
    return n > 1e-14 ? p * inversesqrt(n) : vec3(0.0);
}
float bump(float q) { return max(0.0, sin(PI * clamp(q, 0.0, 1.0))); }
float hash(int a, int b) {
    uint h = uint(a) * 0x27d4eb2du ^ uint(b) * 0x165667b1u;
    h = (h ^ (h >> 15u)) * 0x85ebca6bu;
    h = (h ^ (h >> 13u)) * 0xc2b2ae35u;
    return float(h ^ (h >> 16u)) / 4294967296.0;
}

Cover cover(mat4 basis) {
    vec3 right = basis[0].xyz, up = basis[1].xyz, origin = basis[3].xyz;
    vec3 ht = origin + up * 0.5, ft = ht + right;
    float w = length(right), h = length(up);
    return Cover(ht, ft, ft-up, origin+right*0.5, unit(right), unit(up), unit(cross(right,-up)), w,h,2.0*w+h);
}
vec3 lip(Cover c, float s, float lift) {
    float d = clamp(s,0.0,1.0) * c.total;
    vec3 p;
    if (d <= c.width) p = c.ht + c.fore*d;
    else if (d <= c.width+c.height) p = c.ft - c.top*(d-c.width);
    else p = c.fb - c.fore*(d-c.width-c.height);
    return p + unit(p-c.centre)*lift;
}
vec3 softLip(Cover c, float s, float lift, float soft) {
    return (lip(c,s-soft,lift) + 2.0*lip(c,s,lift) + lip(c,s+soft,lift))*0.25;
}
Ring offRing() { return Ring(vec3(0),UP,-1.0,0.0,0.0); }
Ring run(Cover c, float s0, float q, bool molten, float pulse) {
    float lo = max(0.0,-s0/0.20), hi = min(1.0,(1.0-s0)/0.20);
    if (hi <= lo) return offRing();
    q = mix(lo,hi,q);
    float s = s0 + 0.20*q;
    if (molten) return Ring(lip(c,s,c.height*0.012),c.normal,c.height*0.011,pow(bump(q),0.6),(0.5+0.5*q)*pulse);
    return Ring(softLip(c,s,c.height*0.006,0.025),c.normal,c.height*0.009,bump(q),0.35+0.4*bump(q));
}
Ring fire(Cover c, int ci, int slot, float q, float t) {
    float j = float(slot%2), side = float(ci), u = c.height;
    if (slot < 2) {
        return run(c,fract(t/44.0+j*0.5+side*0.27)*1.22-0.22,q,true,0.8+0.2*sin(t*0.5+j*2.1+side));
    }
    bool foreEdge = slot == 3;
    float phase = t*(foreEdge ? 0.21 : 0.16)+side*2.7+j*1.8;
    float swell = 0.82+0.18*sin(phase), drift = sin(phase*0.63);
    vec3 outward = foreEdge ? c.fore : unit(c.top+1.25*c.fore);
    vec3 along = foreEdge ? c.top : c.fore;
    vec3 root = foreEdge ? c.ft-c.top*c.height*(0.36+side*0.18+0.04*drift) : c.ht+c.fore*c.width*(0.976+0.012*drift);
    float h = u*(foreEdge ? (ci==0 ? 0.22 : 0.135) : 0.205)*swell*strength;
    float bend = sin(1.8*PI*q-0.35+0.3*sin(phase));
    vec3 point = root + h*q*(outward*(0.80+0.255*bend)+UP*(0.48+0.28*q-0.13*bend)+along*(0.18*bend+0.12*sin(phase)));
    return Ring(point,c.normal,u*0.028,pow(1.0-q,0.75)*smoothstep(0.0,0.18,q)*(0.85+0.15*swell),0.16+0.82*pow(1.0-q,1.4));
}
Ring wind(Cover back, Cover front, int slot, float q, float t) {
    float u = back.height;
    if (slot == 0) {
        float ph=t/48.0, e=fract(ph)/0.62;
        if (e>=1.0) return offRing();
        float v = fract(hash(int(floor(ph)),41)+smoothstep(0.0,1.0,e)*0.9-0.24*(1.0-q));
        vec3 point = v<0.5 ? softLip(back,2.0*v,u*0.006,0.03) : softLip(front,2.0-2.0*v,u*0.006,0.03);
        return Ring(point,back.normal,u*0.008,pow(q,1.4)*pow(1.0-q,0.25)*1.6*bump(e),0.3+0.7*q);
    }
    float liftStart = EdgeBeats.x-1.0;
    float charge = (EdgeBeats.z-liftStart)/max(1.0,EdgeBeats.y+2.0-liftStart);
    if (charge<=0.0 || charge>=1.0) return offRing();
    vec3 base = front.ft-front.top*front.height*(0.32-0.12*charge);
    float s = charge*0.18+q*0.72;
    vec3 point = base+front.fore*u*(0.12*s+0.055*sin(PI*s))+front.top*u*0.23*s*s;
    return Ring(point,front.normal,u*0.008,pow(bump(q),0.8)*bump(charge),0.9-0.35*q);
}
vec3 jag(Cover c, float s0, float span, float reach, int re, float q, int i) {
    float s = s0+span*q*reach;
    vec3 p = lip(c,s,c.height*0.006), outward = unit(p-c.centre);
    float k = i>0 && i<8 ? c.height*0.03*reach : 0.0;
    return p+k*(outward*(2.0*hash(re,i)-0.6)+c.normal*(2.0*hash(re,i+20)-1.0));
}
Ring lightning(Cover back, Cover front, int slot, float q, int i, float t) {
    int ch = slot/2;
    float ph = t/5.0+float(ch)*0.5, a = fract(ph);
    int cycle = int(floor(ph));
    if (hash(cycle,11+ch)>0.34 || hash(int(floor(float(cycle)/6.0)),5+ch)>0.72) return offRing();
    Cover c = back;
    if (hash(cycle,3+ch)>=0.5) c=front;
    float s0=0.04+0.7*hash(cycle,9+ch), span=0.15+0.1*hash(cycle,13+ch);
    int re = int(floor(t/1.5))*31+cycle*7+ch;
    float reach=min(1.0,a/0.25), thin=1.0-0.7*smoothstep(0.7,1.0,a);
    if (reach<=0.0) return offRing();
    if (slot%2==0) return Ring(jag(c,s0,span,reach,re,q,i),c.normal,c.height*0.009,thin*(0.55+0.45*hash(re,i+40)),0.65+0.35*hash(re,i+60));
    if (reach<1.0) return offRing();
    vec3 root=jag(c,s0,span,1.0,re,0.5,4), outward=unit(lip(c,s0+span*0.5,0.0)-c.centre);
    vec3 along=unit(jag(c,s0,span,1.0,re,0.625,5)-root);
    float lean=hash(cycle,17+ch)-0.5;
    vec3 point=root+outward*c.height*0.13*q+along*c.height*(0.1*lean*q+bump(q)*(i%2==1 ? 0.022 : -0.022)*hash(re,i+80));
    return Ring(point,c.normal,c.height*0.007,thin*(1.0-q),0.9-0.5*q);
}
Ring water(Cover back, Cover front, int slot, float q, float t) {
    if (slot<2) {
        float corner=(back.width+float(slot)*back.height)/back.total;
        return run(back,corner+0.11*sin(t*0.09+float(slot)*2.4)-0.10,q,false,1.0);
    }
    float phase=fract((t-5.0)/42.0)/0.79;
    if (phase>=1.0) return offRing();
    bool glint=slot==3;
    float sQ=glint ? 0.22+0.56*q : q, swell=bump(phase);
    float s=-0.37+0.64*smoothstep(0.0,1.0,phase)+0.31*(sQ-0.5);
    float edge=0.002+(glint ? 0.044 : 0.030)*bump(sQ)*swell;
    float angle=clamp(s/edge,0.0,PI*0.5);
    vec3 p=front.fb+front.height*(front.fore*(cos(angle)*edge-max(0.0,s-PI*edge*0.5))-front.top*(sin(angle)*edge+min(0.0,s)));
    if (glint) return Ring(p,front.normal,front.height*0.006,bump(q)*swell,0.83+0.17*bump(q));
    return Ring(p,front.normal,front.height*0.015,pow(bump(q),0.85)*swell,0.32+0.29*bump(q));
}
Ring sampleRing(Cover back, Cover front, int slot, int i) {
    float t = Controls.x, q = float(i)*0.125;
    if (element==0) {
        if (slot<4) return fire(back,0,slot,q,t);
        return fire(front,1,slot-4,q,t);
    }
    if (element==1) return wind(back,front,slot,q,t);
    if (element==2 || element==12) return lightning(back,front,slot,q,i,t);
    if (element==5) {
        int side=slot/2;
        Cover c=back;
        if (side==1) c=front;
        bool narrow=slot%2==1;
        float start=-0.24+1.35*fract(t/47.0+float(side)*0.39)-(narrow?0.11:0.0);
        float span=narrow?0.075:0.19;
        float lo=max(0.0,-start/span), hi=min(1.0,(1.0-start)/span);
        if (hi<=lo) return offRing();
        q=mix(lo,hi,q);
        float light=bump(q);
        return Ring(lip(c,start+span*q,c.height*0.006),c.normal,c.height*(narrow?0.006:0.010),
                    light,narrow?0.25+0.42*light:0.48+0.52*light);
    }
    if (element==6) {
        // Plant: grains of pollen leave their own point of the lip, sway as they climb and thin out.
        int ci=slot/3, j=slot%3;
        Cover c=back;
        if (ci==1) c=front;
        float ph=t/38.0+float(j)/3.0+float(ci)*0.17, a=fract(ph), u=c.height;
        vec3 root=lip(c,0.08+0.84*hash(int(floor(ph)),11+j+7*ci),u*0.01), outward=unit(root-c.centre);
        vec3 centre=root+outward*u*0.10*a+UP*u*0.30*a+cross(outward,c.normal)*u*0.04*sin(5.0*a+float(j));
        return Ring(centre+UP*u*0.035*(q-0.5),c.normal,u*0.013,bump(q)*bump(a),0.55+0.45*bump(q));
    }
    if (element==7) {
        // Ice: a long ray off the lip and a short one along it; each glint lasts 7 ticks.
        int ci=slot/4, j=(slot/2)%2;
        Cover c=back;
        if (ci==1) c=front;
        float ph=t/7.0+float(j)*0.5+float(ci)*0.25, light=bump(fract(ph)), u=c.height;
        int cycle=int(floor(ph));
        if (hash(cycle,23+j+5*ci)>0.55) return offRing();
        vec3 p=lip(c,0.05+0.90*hash(cycle,29+j+5*ci),u*0.012), outward=unit(p-c.centre);
        if (slot%2==0) return Ring(p+outward*u*0.085*light*(q-0.35),c.normal,u*0.007,bump(q)*light,0.6+0.4*bump(q));
        return Ring(p+cross(outward,c.normal)*u*0.05*light*(q-0.5),c.normal,u*0.006,bump(q)*light,0.6+0.4*bump(q));
    }
    if (element==9 || element==10) {
        // Mineral, and light on its own ramp: held for a few ticks on one stretch of the lip, then on another. Cut light, not a flow.
        int ci=slot/2, j=slot%2;
        Cover c=back;
        if (ci==1) c=front;
        float ph=t/9.0+float(j)*0.5+float(ci)*0.31, light=fract(ph)<0.7 ? 1.0 : 0.45;
        float s0=floor(10.0*hash(int(floor(ph)),37+j+5*ci))/10.0;
        return Ring(lip(c,s0+0.085*q,c.height*0.006),c.normal,c.height*0.008,min(1.0,6.0*bump(q))*light,0.5+0.5*light);
    }
    if (element==4) {
        Cover c = back;
        if (slot==1) c=front;
        float phase=t/27.0+0.47*float(slot), light=bump(fract(phase));
        float start=0.07+0.68*hash(int(floor(phase)),31+slot);
        return Ring(lip(c,start+0.17*q,c.height*0.006),c.normal,c.height*0.009,
                    bump(q)*light,0.33+0.62*light*bump(q));
    }
    return water(back,front,slot,q,t);
}

void main() {
    element = int(Controls.y);
    strength = clamp(Controls.z,0.0,1.0);
    Cover back = cover(inverse(Back)), front = cover(inverse(Front));
    int vertex = gl_VertexID%6, band = gl_VertexID/30, side = (gl_VertexID/6)%5;
    int i = band + int(vertex==2 || vertex==4 || vertex==5);
    int s = (side + int(vertex==1 || vertex==3 || vertex==4))%5;
    Ring ring = sampleRing(back,front,gl_InstanceID,i);
    // For a perspective projection the W row is the camera-forward axis and the Y row's
    // length is the vertical projection scale, even for a pitched or rolled camera.
    cameraAxis = unit(vec3(ClipFromWorld[0].w, ClipFromWorld[1].w, ClipFromWorld[2].w));
    radial = vec3(0); heat = 0.0;
    if (ring.radius<0.0) { gl_Position = vec4(2.0,2.0,2.0,1.0); return; }
    vec3 next = sampleRing(back,front,gl_InstanceID,min(8,i+1)).p;
    vec3 prev = sampleRing(back,front,gl_InstanceID,max(0,i-1)).p;
    vec3 tangent = unit(next-prev);
    if (dot(tangent,tangent)<0.5) tangent=unit(next-ring.p);
    vec3 n1=unit(cross(tangent,ring.ref));
    if (dot(n1,n1)<0.5) n1=unit(cross(tangent,abs(tangent.y)<0.9 ? UP : vec3(1,0,0)));
    float a=float(s)*2.0*PI/5.0;
    radial=cos(a)*n1+sin(a)*cross(tangent,n1);
    heat=clamp(ring.hot,0.0,1.0);
    float focalY=max(0.001,length(vec3(ClipFromWorld[0].y,ClipFromWorld[1].y,ClipFromWorld[2].y)));
    float unitPerPixel=max(0.05,dot(ring.p-RayEye.xyz,cameraAxis))*2.0/(720.0*focalY);
    float r=clamp(ring.radius,1.1*unitPerPixel,6.0*unitPerPixel);
    float taper=i==0 || i==8 ? 0.0 : max(ring.taper,0.0);
    gl_Position = ClipFromWorld * vec4(ring.p+radial*r*taper*strength,1.0);
}
