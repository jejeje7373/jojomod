#version 330
layout(std140) uniform FlankEcho {
    mat4 CastToClip;
    vec4 Clock;
};
in vec3 Position;
in vec2 UV0;
in float Shade;
out vec3 point;
out vec2 skinUv;
out float shade;
void main() {
    point = Position;
    skinUv = UV0;
    shade = Shade;
    gl_Position = CastToClip * vec4(Position, 1.);
}
