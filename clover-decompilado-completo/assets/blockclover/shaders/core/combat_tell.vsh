#version 330

// Ground tells (client/combat/ClientTells): cells laid on the ground, camera-relative.

layout(std140) uniform CloverVfx {
    mat4 VfxViewProj;
};

in vec3 Position;
in vec2 UV0;    // blocks from the origin: to the side, ahead
in vec4 Shape;  // kind (0 circle, 1 line, 2 cone), length, radius, half angle (radians)
in vec2 Life;   // filled share, opacity

out vec2 tellAt;
flat out vec4 tellShape;
flat out vec2 tellLife;

void main() {
    gl_Position = VfxViewProj * vec4(Position, 1.0);
    tellAt = UV0;
    tellShape = Shape;
    tellLife = Life;
}
