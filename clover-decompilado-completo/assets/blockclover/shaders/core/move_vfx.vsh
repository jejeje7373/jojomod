#version 330

// Move VFX (docs/design/GRIMOIRE_GAME_PORT_PLAN.md B): the moves lab's QUAD_VERT / MESH_VERT (js/pixel-render.js).
// Quads and model faces arrive expanded on the CPU, camera-relative; the per-instance values ride on every vertex.

layout(std140) uniform CloverVfx {
    mat4 VfxViewProj;
    vec4 SmokeDoors[32];
    vec4 SmokeDoorSize;
    vec4 ClashCuts[16];   // two per slot: a clip plane, a cone's shadow, the Nest's frozen breach, or eye clearance (move_vfx.fsh clashCut)
    vec4 CamRight;
    vec4 CamUp;
    vec4 CamForward;
};

in vec3 Position;
in vec2 UV0;       // st: u, v down, 0..1 of the frame
in vec4 Frame;     // origin x, y and size w, h in texels
in vec4 Pal;       // palette a row, palette b row, dither mix, index shift
in vec4 Dis;       // dissolve threshold, seed, rot (bits 0-1 quarter turns, bit 2 mirror x, bit 3 near fade), direct glow luma (< 0: palette)
in float GlowFrom; // a palette sheet: the first hot step plus half its halo weight; a direct-colour sheet: its halo weight

out vec2 vfxSt;
out vec3 vfxView;  // camera-relative position (the camera at the origin)
out vec3 vfxEye;   // eye-space position (x right, y up, -z forward along the camera look)
flat out vec4 vfxFrame;
flat out vec4 vfxPal;
flat out vec4 vfxDis;
flat out float vfxGlowFrom;
flat out vec4 vfxDoor;
flat out vec3 vfxDoorSize;
flat out vec4 vfxCutA;
flat out vec4 vfxCutB;

void main() {
    gl_Position = VfxViewProj * vec4(Position, 1.0);
    vfxSt = UV0;
    vfxView = Position;
    vfxEye = vec3(dot(Position, CamRight.xyz), dot(Position, CamUp.xyz), -dot(Position, CamForward.xyz));
    vfxFrame = Frame;
    vfxPal = Pal;
    vfxDis = Dis;
    vfxGlowFrom = GlowFrom;
    // Dis.z above the rot bits: the door slot (6 bits), the clash tint (2) and the clash cut slot (4)
    int door = (int(Dis.z) >> 4) & 63;
    int cut = (int(Dis.z) >> 12) & 15;
    vfxCutA = cut > 0 ? ClashCuts[cut * 2 - 2] : vec4(0.0);
    vfxCutB = cut > 0 ? ClashCuts[cut * 2 - 1] : vec4(0.0);
    vfxDoor = door > 0 ? SmokeDoors[door - 1] : vec4(0.0);
    vfxDoorSize = SmokeDoorSize.xyz;
}
