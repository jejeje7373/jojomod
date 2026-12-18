#version 330
layout(std140) uniform KikkaContact { mat4 Clip; vec4 Feet[96]; };
out vec2 contact;
void main() {
    const vec2 corners[6]=vec2[6](vec2(-1,-1),vec2(1,-1),vec2(1,1),vec2(-1,-1),vec2(1,1),vec2(-1,1));
    contact=corners[gl_VertexID];
    gl_Position=Clip*vec4(Feet[gl_InstanceID].xyz+vec3(contact.x*.58,0.,contact.y*.725),1.);
}
