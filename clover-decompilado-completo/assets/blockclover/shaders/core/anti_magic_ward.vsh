#version 330
layout(std140) uniform AntiMagicWard {
    mat4 WardToClip;
    vec4 Params;
};
in vec3 Position;
in vec2 UV0;
in float Shade;
out vec2 vUv;
out float vShade;
void main() {
    vUv = UV0;
    vShade = Shade;
    gl_Position = WardToClip * vec4(Position, 1.0);
}
