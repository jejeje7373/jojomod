#version 330
layout(std140) uniform SwordView { mat4 Projection; mat4 View; };
in vec3 Position;
in vec4 Pigment;
in vec2 PaintUv;
in vec3 Brush;
in float Kind;
in vec2 Fringe;
out vec4 ink;
out vec2 uv;
out vec3 brush;
out vec2 fringe;
flat out int kind;
out float eyeDepth;
void main() {
    vec4 eye = View * vec4(Position,1.0);
    eye.xy += Fringe;
    gl_Position = Projection * eye;
    eyeDepth = -eye.z;
    uv = PaintUv;
    brush = Brush;
    ink = Pigment;
    kind = int(Kind + .5);
    fringe = sign(Fringe);
}
