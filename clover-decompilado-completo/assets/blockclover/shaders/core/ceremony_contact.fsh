#version 330
layout(std140) uniform CeremonyVisual {
    mat4 modelViewMatrix; mat4 projectionMatrix; mat4 modelMatrix;
    mat4 Back; mat4 Front; mat4 Spine;
    vec4 State; vec4 Viewport; vec4 Dye; vec4 Dimensions; vec4 Eye; vec4 SpineMin; vec4 SpineMax;
    vec4 Paper; vec4 Lighting; vec4 Window;
};
in vec2 q;out vec4 fragColor;void main(){float d=State.z<0.?max(abs(q.x),abs(q.y)):length(q); fragColor=State.z<0.?vec4(.36,.94,.48,.32*(1.-smoothstep(.79,1.,d))):vec4(.13,.10,.06,.32*(1.-smoothstep(.0,1.,d)));fragColor.a*=1.-Lighting.w;}
