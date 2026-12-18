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

        in vec2 coord;   
        void main(){
            float r=length(coord);
            if(r>=1.) discard;
            float a=atan(coord.y,coord.x);
            float ray=.55+.45*smoothstep(.18,1.,sin(7.*a+.17*sin(clock)+2.*r)+.35*sin(12.*a));
            float density=exp(-3.7*r*r)*(1.-smoothstep(.74,1.,r));
            vec3 color=mix(vec3(1.,.78,.30),vec3(.085,.016,.055),crimson);
            if(crimson>.5) color+=vec3(.75,.013,.09)*exp(-6.*r*r);
            fragColor=vec4(color,light*density*(.29+.33*ray));
        }
