#version 330

// Enemy drop glint (client/world/DropGlint; the World lab's drops page runs this same file): one card per piece.
// A beam stands on its point and turns about the vertical toward the eye, a star faces the eye, a ring lies flat.

layout(std140) uniform CloverVfx {
    mat4 VfxViewProj;
    vec4 VfxDepth;
};

in vec3 Position;   // the piece's point, camera-relative: a beam's foot, a star's or a ring's middle
in vec2 UV0;        // the corner, -1..1
in vec4 Shape;      // half width, half height (blocks, already scaled for distance), the piece's own 0..1, kind (0 beam, 1 star, 2 ring)
in vec4 Extra;      // seed 0..1, time (ticks, wrapped at 4096), the distance scale, the glow's gain
in vec4 Tint;       // the item's colour, and how far the sign is faded in

out vec2 glintAt;
flat out vec4 glintShape;
flat out vec4 glintExtra;
flat out vec4 glintTint;

void main() {
    float dist = max(length(Position), 0.0001);
    vec3 back = Position / dist;   // from the eye to the piece
    vec3 c = cross(back, vec3(0.0, 1.0, 0.0));
    float l = length(c);
    vec3 right = l > 0.001 ? c / l : vec3(1.0, 0.0, 0.0);
    vec3 up = vec3(0.0, 1.0, 0.0);
    vec3 mid = Position;
    if (Shape.w < 0.5) {
        mid += up * Shape.y;
    } else if (Shape.w < 1.5) {
        up = cross(right, back);
    } else {
        right = vec3(1.0, 0.0, 0.0);
        up = vec3(0.0, 0.0, 1.0);
    }
    vec2 at = UV0 * Shape.xy;
    glintAt = at / Extra.z;   // in the sign's own blocks: its texels grow with the distance scale
    glintShape = Shape;
    glintExtra = Extra;
    glintTint = Tint;
    gl_Position = VfxViewProj * vec4(mid + right * at.x + up * at.y, 1.0);
}
