#version 330
in vec2 uv; in vec3 offset; flat in float intensity;
out vec4 fragColor;
void main(){
#ifdef MOTE
    float r=length(uv);
    if(r>=1.||intensity<=0.)discard;
    float alpha=r<.30?mix(1.,.75,r/.30):mix(.75,0.,(r-.30)/.70);
    vec3 tint=mix(vec3(1.),vec3(.824,.941,.961),clamp(r/.30,0.,1.));
    tint=mix(tint,vec3(.675,.863,.863),clamp((r-.30)/.70,0.,1.));
    fragColor=vec4(tint*vec3(.769,.933,.941)*alpha*intensity,1.);
#elif defined(GLINT)
    vec2 p=abs(uv);
    float rays=max(exp(-p.y*16.)*pow(max(0.,1.-p.x),1.6),exp(-p.x*16.)*pow(max(0.,1.-p.y),1.6));
    float flare=exp(-dot(p,p)*10.);
    float alpha=intensity*(rays+flare*.65);
    if(alpha<.016)discard;
    fragColor=vec4(mix(vec3(1.,.69,.27),vec3(1.,.97,.80),flare)*min(1.,alpha),1.);
#else
    float r2=dot(offset,offset);
    if(r2>=1.)discard;
    float spill=.215*intensity*(1.-r2)*(1.-r2);
    fragColor=vec4(floor(vec3(1.,.742,.366)*spill*255.+.5)/255.,0.);
#endif
}
