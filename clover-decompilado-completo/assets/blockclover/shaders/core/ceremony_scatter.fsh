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

         in vec2 q;
        void main(){
            float r=dot(q,q);
            if (r>=1.) discard;
            // Give the light at the binding a broad shoulder below the hand.
            // The ascending rays above it can then show the eyes between them.
            float above=max(0.,q.y-.035);
            float scatterRadius=r+2.6*above*above;
            float inner=exp(-13.*scatterRadius);
            float haze=(.16*exp(-4.*scatterRadius)+.56*inner)*(1.-smoothstep(.75,1.,r));
            vec3 ivory=mix(vec3(1.,.85,.43),vec3(1.,.99,.81),inner);
            fragColor=vec4(ivory,haze*light);
        }
