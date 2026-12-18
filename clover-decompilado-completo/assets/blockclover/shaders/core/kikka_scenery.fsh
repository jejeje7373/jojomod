#version 330
#moj_import <blockclover:kikka_court_bounds.glsl>
layout(std140) uniform KikkaStage { mat4 Clip; vec4 EyeShot; ivec4 Material; };
uniform sampler2D StageAtlas;
in vec3 relativePoint;
in vec3 localPoint;
in vec2 uv;
in vec3 pigment;
flat in int layer;
out vec4 fragColor;

vec4 mip(vec2 coord,int level){
    int size=16>>level,offset=32-2*size;
    ivec2 origin=ivec2((layer%16)*32+offset,(layer/16)*16);
    return texelFetch(StageAtlas,origin+ivec2(fract(coord)*float(size)),0);
}
vec4 tile(vec2 coord){
    float footprint=max(length(dFdx(coord)),length(dFdy(coord)))*16.;
    float lod=clamp(log2(max(1.,footprint)),0.,4.);
    int a=int(floor(lod));return mix(mip(coord,a),mip(coord,min(4,a+1)),fract(lod));
}
bool inCourtBounds(vec2 p,vec4 bounds){
    return all(greaterThanEqual(p,bounds.xy)) && all(lessThan(p,bounds.zw));
}
float hash(vec2 pos){return fract(sin(dot(pos,vec2(17.31,89.1)))*14937.47);}
float noise(vec2 p){vec2 c=floor(p),f=fract(p);f=f*f*(3.-2.*f);
    return mix(mix(hash(c),hash(c+vec2(1.,0.)),f.x),mix(hash(c+vec2(0.,1.)),hash(c+1.),f.x),f.y);}

void main(){
    int mode=Material.x;
    vec3 world=relativePoint+EyeShot.xyz;
    if(mode==7){
        vec3 ray=normalize(relativePoint);float h=max(ray.y,0.);
        vec3 sky=mix(vec3(.79,.85,.85),vec3(.32,.59,.80),sqrt(h));
        vec2 p=ray.xz/max(h,.015)*1.9;
        float cloud=noise(p)*.57+noise(p*2.2)*.28+noise(p*5.3)*.15;
        fragColor=vec4(mix(sky,vec3(.97,.95,.89),smoothstep(.58,.665,cloud)*smoothstep(.025,.125,h)*.7),1.);
        return;
    }
    bool arena=EyeShot.w>7.5, high=EyeShot.w==4.;
    if(!high && (mode==0||mode==5||mode==8) &&
       (inCourtBounds(world.xz,court_footprint)||inCourtBounds(world.xz,court_apron)))discard;
    vec3 haze=arena?vec3(.68,.78,.80):vec3(.78,.83,.82);
    float dist=length(relativePoint);
    float fog=smoothstep(arena?125.:(high?2800.:460.),arena?570.:(high?9700.:4200.),dist);
    vec3 n=normalize(cross(dFdx(relativePoint),dFdy(relativePoint)));
    if(dot(n,-relativePoint)<0.)n=-n;
    vec3 sun=normalize(vec3(-.58,.72,-.38));
    vec3 col=pigment;
    if(mode==0){
        if(n.y<0.)n=-n;
        col*=.82+.20*dot(n,normalize(vec3(-.52,.78,-.43)));
        col=mix(col,haze,fog*.94);
        float edge=min(min(world.x+1344.,8128.-world.x),min(world.z+4544.,4672.-world.z));
        col=mix(vec3(.79,.85,.85),col,smoothstep(0.,1450.,edge));
    }else if(mode==1 || mode==6){
        vec3 ln=abs(normalize(cross(dFdx(localPoint),dFdy(localPoint))));
        vec2 st=ln.y>.68?localPoint.xz:ln.x>ln.z?vec2(localPoint.z,-localPoint.y):vec2(localPoint.x,-localPoint.y);
        vec4 t=tile(st);if(t.a<.3)discard;
        col=mix(t.rgb*(.78+.27*dot(n,sun)+.05*max(n.y,0.)),haze,fog*.94);
    }else if(mode==2){
        float light=.76+.32*dot(n,normalize(vec3(-.63,.65,-.43)))+.075*max(n.y,0.);
        col=mix(col*light,haze,fog);
    }else if(mode==3 || mode==4){
        vec4 t=tile(uv);if(t.a<(mode==4?.5:.34))discard;
        col=mode==4?t.rgb*col:mix(t.rgb*(.71+.22*col.r+.15*dot(n,sun)),haze,fog*.94);
    }else{
        if(mode==8 || layer!=Material.y)col=tile(world.xz).rgb;
        col=mix(col*(mode==8?.95:.94),haze,fog*.94);
    }
    fragColor=vec4(col,1.);
}
