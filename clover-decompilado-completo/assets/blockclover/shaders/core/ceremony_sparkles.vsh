#version 330
layout(std140) uniform CeremonyVisual {
    mat4 modelViewMatrix; mat4 projectionMatrix; mat4 modelMatrix;
    mat4 Back; mat4 Front; mat4 Spine;
    vec4 State; vec4 Viewport; vec4 Dye; vec4 Dimensions; vec4 Eye; vec4 SpineMin; vec4 SpineMax;
    vec4 Paper; vec4 Lighting; vec4 Window;
};
in vec3 Position; in vec3 Normal; in vec2 Uv; in vec4 Extra; in vec3 Other; in vec3 Next; in vec3 NextNormal;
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
#define receiptTime State.z
out vec2 particleUv;

            
               
            out float energy; out float flare; out float warmth;
            void main() {
                bool ambient=grain.x<0.;
                float life=ambient ? fract(-grain.x+clock/grain.y) : clamp((clock-grain.x)/grain.y,0.,1.);
                float pulse=smoothstep(0.,.27,life)*(1.-smoothstep(.50,1.,life));
                float lit=smoothstep(.3,4.,clock)*(1.-smoothstep(receiptTime-.45,receiptTime+1.05,clock));
                lit*=1.-.76*crimson*smoothstep(24.,29.,clock);
                energy=pulse*lit*(ambient?.70:1.)*(.65+.35*grain.w);
                if(energy<.004){gl_Position=vec4(2.,2.,2.,1.);return;}
                flare=smoothstep(.65,.93,grain.z);
                warmth=grain.w;
                vec3 p=position;
                p.x+=sin(grain.z*6.283+life*2.1)*.16;
                p.z+=cos(grain.w*6.283+life*2.4)*.13;
                p.y+=(life-.5)*(ambient?.40:.60);
                vec4 eye=modelViewMatrix*vec4(p,1.);
                energy*=smoothstep(.75,1.8,-eye.z);
                float diameter=(.055+.054*grain.w+.072*flare)*projectionPixels/max(.1,-eye.z);
                float diam=clamp(diameter,2.,17.);
                gl_Position=projectionMatrix*eye; gl_Position.xy+=Uv*diam/Viewport.zw*gl_Position.w; particleUv=Uv;
            }
