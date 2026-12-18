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
out vec2 particleUv;

        
            
        out float fade; out float seed; out float spark;
        void main(){
            seed=grain.x;
            float life=fract(grain.y+clock*(.27+.30*grain.z));
            float angle=6.28318*(grain.x+(.045+.07*grain.w)*life)+.19*sin(clock+grain.y*8.);
            float r=(.12+pow(life,.72)*(.35+grain.z*2.85))*(1.-.48*crimson);
            vec3 p=vec3(cos(angle)*r,-.32+life*(.42+grain.w*2.55),sin(angle)*r);
            // Some gold grains fall outside the lifting plume, catching the rays on their descent.
            if(crimson<.5 && grain.x>.74) p.y=1.65+grain.w*1.3-life*3.6;
            vec4 eye=modelViewMatrix*vec4(p,1.);
            float blink=.62+.38*pow(.5+.5*sin(clock*5.+grain.z*19.),3.);
            fade=sin(life*3.14159)*light*blink*smoothstep(floorY,floorY+.09,p.y);
            if(crimson>.5 && grain.x>.55) fade=0.;
            spark=step(.77,grain.w)*(1.-crimson);
            float size=mix(.018,.10,pow(grain.z,2.))*(1.+spark*1.5);
            float diam=clamp(size*projectionPixels/max(.1,-eye.z),1.,60.);
            gl_Position=projectionMatrix*eye; gl_Position.xy+=Uv*diam/Viewport.zw*gl_Position.w; particleUv=Uv;
        }
