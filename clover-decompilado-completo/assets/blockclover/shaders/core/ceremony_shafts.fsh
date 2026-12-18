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

         
        in vec3 band; in vec3 n; in vec3 toEye;
        void main(){
            float density=abs(dot(normalize(n),normalize(toEye)));
            float profile=mix(.21,1.,pow(density,1.45));
            float taper=1.-smoothstep(.05,1.,band.x);
            float motion=.90+.10*sin(clock*2.1+band.z*12.+band.x*4.);
            float a=band.y*light*profile*taper*motion;
            vec3 hue=mix(vec3(1.,.77,.31),vec3(1.,.99,.83),taper*profile*.85);
            fragColor=vec4(hue,.42*a);
        }
