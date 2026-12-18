#version 330
layout(std140) uniform CeremonyVisual {
    mat4 modelViewMatrix; mat4 projectionMatrix; mat4 modelMatrix;
    mat4 Back; mat4 Front; mat4 Spine;
    vec4 State; vec4 Viewport; vec4 Dye; vec4 Dimensions; vec4 Eye; vec4 SpineMin; vec4 SpineMax;
    vec4 Paper; vec4 Lighting; vec4 Window;
};
in vec3 Position; in vec3 Normal; in vec2 Uv; in vec4 Extra; in vec3 Other; in vec3 Next; in vec3 NextNormal;
out vec2 q; void main(){q=Uv*2.-1.;gl_Position=projectionMatrix*modelViewMatrix*vec4(Position,1.);}
