#version 330
layout(std140) uniform CeremonyVisual {
    mat4 modelViewMatrix; mat4 projectionMatrix; mat4 modelMatrix;
    mat4 Back; mat4 Front; mat4 Spine;
    vec4 State; vec4 Viewport; vec4 Dye; vec4 Dimensions; vec4 Eye; vec4 SpineMin; vec4 SpineMax;
    vec4 Paper; vec4 Lighting; vec4 Window;
};
#define position Position
#define normal Normal
#define uv Uv
#define bands Extra.xyz
#define origin Other
#define grain Extra
#define clock State.x
#define light State.y
#define kind State.z
#define crimson State.w
#define floorY Viewport.x
#define projectionPixels Viewport.y
#define normalMatrix mat3(modelViewMatrix)
out vec4 fragColor;
in vec2 particleUv;

         in float fade; in float seed; in float spark;
        void main(){
            vec2 q=abs(particleUv);
            float d=length(q);
            if(d>1. || fade<.003) discard;
            float halo=exp(-6.4*d*d);
            float diamond=1.-smoothstep(.18,1.,q.x+q.y);
            float arms=max(1.-q.x*10.-q.y,1.-q.y*10.-q.x);
            float alpha=clamp(.55*halo+.83*diamond+spark*max(0.,arms),0.,1.)*fade;
            vec3 gold=mix(vec3(1.,.67,.19),vec3(1.,1.,.83),max(diamond,seed*.58));
            vec3 ember=mix(vec3(.73,.018,.11),vec3(1.,.35,.23),seed*.64+diamond*.32);
            fragColor=vec4(mix(gold,ember,crimson),alpha);
        }
