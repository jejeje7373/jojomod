#version 330
layout(std140) uniform CeremonyVisual {
    mat4 modelViewMatrix; mat4 projectionMatrix; mat4 modelMatrix;
    mat4 Back; mat4 Front; mat4 Spine;
    vec4 State; vec4 Viewport; vec4 Dye; vec4 Dimensions; vec4 Eye; vec4 SpineMin; vec4 SpineMax;
    vec4 Paper; vec4 Lighting; vec4 Window;
};
in vec2 coord;out vec4 fragColor;void main(){
        vec2 offset=(coord-Eye.xy)*vec2(Viewport.x,1.);float nearBook=exp(-2.9*dot(offset,offset));
        vec3 factor=vec3(1.)-State.w*mix(vec3(.40,.32,.16),vec3(.18,.17,.11),nearBook)-State.y*vec3(.02,.04,.12)*(1.-nearBook);
        vec3 light=State.y*nearBook*vec3(.19,.125,.034)+State.w*(1.-nearBook)*vec3(.002,.009,.026);
        fragColor=vec4(State.z>.5?light:factor,1.);}
