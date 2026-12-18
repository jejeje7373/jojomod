#version 330
uniform sampler2D SceneDepth;
uniform sampler2D ToolVolume;
layout(std140) uniform FieldAura {
    mat4 LocalFromClip;
    vec4 Eye;
    vec4 Low;
    vec4 Size;
    vec4 Dimensions;
    vec4 Motion;
};
in vec2 texCoord;
out vec4 fragColor;
#define vEye Eye.xyz
#define uLow Low.xyz
#define uSize Size.xyz
#define uScale Motion.x
#define uTime Motion.y
#define uImpact Motion.z
#define uStrength Motion.w

vec2 layer(vec2 pixel, int z) {
    vec2 tile=vec2(z%8,z/8)*Dimensions.xy;
    return texture(ToolVolume,(tile+pixel)/vec2(textureSize(ToolVolume,0))).rg;
}
vec2 field(vec3 p) {
    vec3 ijk=clamp((p-uLow)/uSize*Dimensions.xyz-.5,vec3(0.),Dimensions.xyz-1.);
    int z=int(floor(ijk.z));
    vec2 f=mix(layer(ijk.xy+.5,z),layer(ijk.xy+.5,min(z+1,int(Dimensions.z)-1)),fract(ijk.z));
    return vec2(f.r*.24-.04,f.g);
}
vec3 normalAt(vec3 p) {
    const float e=.012;
    return normalize(vec3(field(p+vec3(e,0,0)).x-field(p-vec3(e,0,0)).x,
                          field(p+vec3(0,e,0)).x-field(p-vec3(0,e,0)).x,
                          field(p+vec3(0,0,e)).x-field(p-vec3(0,0,e)).x)+vec3(.00001));
}
void main() {
    
    vec2 ndc=texCoord*2.-1.;
    vec4 through=LocalFromClip*vec4(ndc,.5,1.);
    vec3 dir=normalize(through.xyz/through.w-vEye);
    vec3 inv=1./mix(vec3(.000001),dir,greaterThan(abs(dir),vec3(.000001)));
    vec3 exitDist=max((uLow-vEye)*inv,(uLow+uSize-vEye)*inv);
    float farT=min(exitDist.x,min(exitDist.y,exitDist.z));
    float visibleT=farT;
    float depth=texture(SceneDepth,texCoord).r;
    if(depth>0.) {
        vec4 hit=LocalFromClip*vec4(ndc,Eye.w>.5?depth:depth*2.-1.,1.);
        if(abs(hit.w)>.0000001)visibleT=min(farT,dot(hit.xyz/hit.w-vEye,dir));
    }

    vec3 safeDir = mix(vec3(.000001),dir,greaterThan(abs(dir),vec3(.000001)));
    vec3 nearPlane = min((uLow-vEye)/safeDir, (uLow+uSize-vEye)/safeDir);
    float travel=max(0.,max(nearPlane.x,max(nearPlane.y,nearPlane.z)));
    float front=-1., alpha=0., core=0., face=1., metalFlash=0.;
    for(int i=0;i<100;i++) {
        if(travel>=farT || (travel>=visibleT && front<0.))break;
        vec3 p = vEye+dir*travel;
        vec2 f = field(p);
        vec3 cell = floor(p*16.+.5)/16.;
        float roll=.5+.5*sin(11.*cell.y+10.*cell.z+7.*cell.x-uTime*3.9+
                             1.24*sin(15.*cell.x-8.*cell.y+17.*cell.z+uTime*2.4));
        float crest=smoothstep(.22,.91,roll);
        float iron=smoothstep(.54,.92,f.y);
        if(f.x<.002) {
            // Surface light travels *over* the physical tool. The shaft keeps its grain,
            // while a working iron face takes a stronger wash and its bevel fires mint.
            float grazing=1.-smoothstep(.12,.72,abs(dot(normalAt(p),dir)));
            float film=.27+.17*crest+iron*(.12+.20*uImpact);
            face=mix(film,.91,grazing)*smoothstep(.02,.17,f.y);
            metalFlash=iron*(.24+.39*uImpact+.23*grazing);
            break;
        }
        // The broad banks break into joined, model-local voxels. Inner samples still
        // meet the actual iron rather than rounding off the shears or filling their eyes.
        float cellDistance=field(cell).x;
        float steppedDistance=mix(f.x,cellDistance,.93*smoothstep(.007,.068,f.x));
        float reach=uScale*mix(.070,.134,f.y)*(.92+.35*uScale)*(.72+.60*crest)*(1.+.28*uImpact*f.y);
        reach=min(.19*uScale,reach);
        float stepSize=max(.008, f.x-reach-.041);
        float mantle=1.-smoothstep(.12,1.,steppedDistance/reach);
        float hot=1.-smoothstep(.005,reach*.51,f.x);
        // Neighbouring close tones roll through a crest, as in the grimoire volumes.
        float shade=floor((.35+.46*crest+.14*sin(11.*cell.z+6.*cell.y-uTime))*8.)/8.;
        float density=(mantle*(12.+9.*shade)+hot*24.)*(.86+.32*f.y+.40*uImpact*iron)
                     *smoothstep(.01,.18,f.y)/sqrt(uScale);
        // A player can walk straight through a working implement. Feather the vapour
        // in the first handspan in front of the eye, so it never becomes a solid screen.
        density*=smoothstep(.05,.28,travel);
        // Opaque geometry limits the visible length of this segment. Still find the
        // tool surface on this ray so the wash on a face doesn't depend on step phase.
        float visibleStep=clamp(visibleT-travel,0.,stepSize);
        float weight=(1.-alpha)*(1.-exp(-density*visibleStep));
        if(weight>.0003 && front<0.)front=travel;
        core+=weight*(.10*shade+hot*(.34+.45*f.y+.26*uImpact*iron));
        alpha+=weight;
        travel+=stepSize;
    }
    if(front<0. || alpha*face*uStrength<.014)discard;
    // The episode's emerald fringe brightens to yellow-green directly at the lit edge.
    float light=clamp(core/alpha,0.,1.);
    vec3 tint=mix(vec3(.012,.72,.078),vec3(.25,.99,.12),light);
    tint=mix(tint,vec3(.62,1.,.47),clamp(metalFlash+.37*smoothstep(.58,.93,light),0.,1.));
    fragColor=vec4(1.055*pow(tint,vec3(1./2.4))-.055,alpha*face*uStrength);
}
