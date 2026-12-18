#version 330
layout(std140) uniform FieldObject { mat4 Clip; vec4 Light; vec4 Soft; };
in vec3 Position;
in vec2 UV;
in vec3 Paint;
out vec2 texCoord;
out vec3 shade;
void main() {
    gl_Position=Clip*vec4(Position,1.);
    texCoord=UV;
    shade=Paint*Light.rgb;
}
