#version 330
// Hit feel (client.combat.ClientHitFeelGpu): burst voxels, soft light discs and the impact frame share one vertex stream.
layout(std140) uniform HitFeelView { mat4 Projection; mat4 View; };
in vec3 Position;
in vec4 Tint;
in vec3 Disc;
out vec4 tint;
out vec3 disc;
void main() {
    gl_Position = Projection * View * vec4(Position, 1.0);
    tint = Tint;
    disc = Disc;
}
