#version 330
layout(std140) uniform CeremonyVisual {
    mat4 modelViewMatrix; mat4 projectionMatrix; mat4 modelMatrix;
    mat4 Back; mat4 Front; mat4 Spine;
    vec4 State; vec4 Viewport; vec4 Dye; vec4 Dimensions; vec4 Eye; vec4 SpineMin; vec4 SpineMax;
    vec4 Paper; vec4 Lighting; vec4 Window;
};
uniform sampler2D BookMap;
uniform sampler2D FoilMap;
in vec2 texCoord; in vec4 trim; in vec3 worldNormal; in vec3 point;
out vec4 fragColor;
// The native image manager also accepts resource packs that only supply mip 0.
// Average the same aligned 2x2 and 4x4 print islands as the lab's two bounded mip levels.
vec4 pigmentAt(sampler2D sheet,int level){
    int width=1<<level; ivec2 size=textureSize(sheet,0);
    ivec2 base=(clamp(ivec2(texCoord*vec2(size)),ivec2(0),size-1)/width)*width;
    vec4 sum=vec4(0.);
    for(int y=0;y<width;y++) for(int x=0;x<width;x++) sum+=texelFetch(sheet,base+ivec2(x,y),0);
    return sum/float(width*width);
}
vec4 samplePrint(sampler2D sheet,float lod){
    int low=int(lod);
    vec4 a=pigmentAt(sheet,low);
    return lod==float(low)?a:mix(a,pigmentAt(sheet,low+1),fract(lod));
}
void main(){
    if(State.z<0.) {fragColor=vec4(trim.rgb*mix(vec3(1.),texture(BookMap,texCoord).rgb,trim.w),1.-Lighting.w);return;}
    vec2 px=texCoord*vec2(textureSize(BookMap,0)), dx=dFdx(px),dy=dFdy(px);
    float lod=clamp(.5*log2(max(1.,max(dot(dx,dx),dot(dy,dy)))),0.,2.);
    vec4 pigment=samplePrint(BookMap,lod);
    if(pigment.a<.1) discard;
    vec3 n=normalize(worldNormal), sun=normalize(vec3(.2,1.,-.7));
    float shade=min(1.,.4+.6*max(0.,dot(n,sun))+.6*max(0.,dot(n,normalize(vec3(-.2,1.,.7)))));
    vec3 ink=pigment.rgb, lit=ink*shade*vec3(1.,.98,.95);
    float glow=State.y;
    if(State.z<3.) {
        float luma=dot(ink,vec3(.2126,.7152,.0722));
        float foil=texCoord.y*16.<7.&&texCoord.x*32.<22.5?smoothstep(mix(Paper.x,Paper.y,.3),Paper.y,luma):0.;
        float glint=smoothstep(.38,.91,dot(normalize(-point),reflect(-sun,n)))*max(0.,dot(sun,n));
        vec3 dyed=ink*(.35+shade)*mix(vec3(1.),Dye.rgb,.14)+Dye.rgb*(.035+.07*shade);
        lit=mix(lit,dyed+mix(Dye.rgb,vec3(1.,.96,.84),.58)*foil*(.06+.29*glint),glow);
    } else {
        float foil=samplePrint(FoilMap,lod).a;
        if(State.z==4.)lit=mix(lit,mix(vec3(.943,.95,.77),vec3(.994,.982,.84),foil),Lighting.y*.95);
    }
    fragColor=vec4(lit,1.-Lighting.w);
}
