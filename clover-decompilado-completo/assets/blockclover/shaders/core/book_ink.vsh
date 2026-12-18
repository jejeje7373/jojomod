#version 330

layout(std140) uniform CloverInkView { mat4 ClipFromWorld; };
in vec3 Position;
in vec2 InkUv;
in float InkAmount;
out vec2 texCoord;
flat out float strength;

void main() {
    gl_Position = ClipFromWorld * vec4(Position, 1.0);
    texCoord = InkUv;
    strength = InkAmount;
}
