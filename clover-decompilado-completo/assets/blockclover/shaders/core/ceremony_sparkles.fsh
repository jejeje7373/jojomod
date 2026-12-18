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

            in float energy; in float flare; in float warmth;
            void main() {
                vec2 p=abs(particleUv);
                float r=dot(p,p);
                if(r>1. || energy<.004) discard;
                float core=1.-smoothstep(.14,.75,p.x+p.y);
                float points=max(0.,1.-min(p.x+8.*p.y,p.y+8.*p.x));
                float alpha=energy*min(1.,.35*exp(-4.*r)+core+flare*points);
                vec3 color=mix(vec3(1.,.69,.35),vec3(1.,.96,.80),max(core,.75*warmth));
                fragColor=vec4(color,alpha);
            }
