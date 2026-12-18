#version 330

// Boar rush dust (client/combat/BoarDust): one camera-turned card per piece; the fragment shader carves the volume.

layout(std140) uniform CloverVfx {
    mat4 VfxViewProj;
    vec4 VfxDepth;   // x: 1 when the window depth is clip z/w as it is, 0 when it is halved and lifted
};

in vec3 Position;   // the piece's middle, camera-relative
in vec2 UV0;        // the corner, -1..1
in vec4 Shape;      // half extent (blocks), age 0..1, seed, kind (0 puff, 1 clod, 2 streak)
in vec4 Axis;       // the boar's travel (unit), and the puff's roll (radians) or the streak's half length
in vec4 Tint;       // the ground's colour, lit; the light's strength

out vec2 dustAt;
flat out vec3 dustMid;
flat out vec3 dustRight;
flat out vec3 dustUp;
flat out vec3 dustBack;
flat out vec4 dustShape;
flat out vec4 dustAxis;
flat out vec4 dustTint;

void main() {
    float dist = max(length(Position), 0.0001);
    vec3 back = Position / dist;   // from the eye to the piece
    vec3 right, up;
    vec2 size = vec2(Shape.x);
    if (Shape.w > 1.5) {
        right = Axis.xyz;
        vec3 c = cross(right, back);
        float l = length(c);
        up = l > 0.001 ? c / l : vec3(0.0, 1.0, 0.0);
        size = vec2(Axis.w, Shape.x);
    } else {
        vec3 c = cross(back, vec3(0.0, 1.0, 0.0));
        float l = length(c);
        right = l > 0.001 ? c / l : vec3(1.0, 0.0, 0.0);
        up = cross(right, back);
    }
    dustAt = UV0 * size;
    dustMid = Position;
    dustRight = right;
    dustUp = up;
    dustBack = back;
    dustShape = Shape;
    dustAxis = Axis;
    dustTint = Tint;
    gl_Position = VfxViewProj * vec4(Position + right * dustAt.x + up * dustAt.y, 1.0);
}
