#version 330
#moj_import <blockclover:lotus_door.glsl>
#moj_import <blockclover:defender_sightline.glsl>

// The halo coverage (tools/labs/moves/js/pixel-render.js FRAG, uGlowPass 2): every effect texel drawn as its sheet's
// halo weight (0 for the other effect layers, so they hide the glow behind them). The weight rides in the GlowFrom
// attribute (a palette sheet, vfxDis.w < 0, has half of it in the fraction). HALO_BLEND: a blended sheet keeps its texel alpha (a fade-in fades its glow);
// otherwise cutout, as the visible draw. Vertex shader: core/move_vfx.

uniform sampler2D VfxSheet;

in vec2 vfxSt;
in vec3 vfxView;
in vec3 vfxEye;
flat in vec4 vfxCutA;
flat in vec4 vfxCutB;
flat in vec4 vfxFrame;
flat in vec4 vfxPal;
flat in vec4 vfxDis;
flat in float vfxGlowFrom;

out vec4 fragColor;

// move-core.js hash32, as core/move_vfx.fsh
uint haloHash(uint a, uint b, uint c) {
    uint h = (a * 0x27d4eb2du) ^ (b * 0x165667b1u) ^ (c * 0x9e3779b1u);
    h = (h ^ (h >> 15u)) * 0x85ebca6bu;
    h = (h ^ (h >> 13u)) * 0xc2b2ae35u;
    return h ^ (h >> 16u);
}

void main() {
    if (openSmokeDoor(vfxView)) discard;
    vec2 st = vfxSt;
    int rt = int(vfxDis.z);
    if ((rt & 4) != 0) st.x = 1.0 - st.x;
    int turns = rt & 3;
    for (int i = 0; i < 3; i++) {
        if (i >= turns) break;
        st = vec2(st.y, 1.0 - st.x);
    }
    ivec2 tx = ivec2(clamp(floor(st * vfxFrame.zw), vec2(0.0), vfxFrame.zw - 1.0));
    vec4 s = texelFetch(VfxSheet, ivec2(vfxFrame.xy) + tx, 0);
#ifdef HALO_BLEND
    if (s.a < 0.004) discard;
#else
    if (s.a < 0.5) discard;
#endif
    if (vfxDis.x > 0.0 && float(haloHash(uint(tx.x), uint(tx.y), uint(vfxDis.y))) / 4294967296.0 < vfxDis.x) discard;
    if (vfxCutB.w == -3.0 && vfxCutA.z > 0.0) {
        float keep = defenderSightlineKeep(vfxEye, length(vfxView), vfxCutA.yzw);
        if (keep < (0.5 + float(haloHash(uint(tx.x), uint(tx.y), 317u))) / 4294967296.0) discard;
    }
    float weight = vfxDis.w < 0.0 ? fract(vfxGlowFrom) * 2.0 : vfxGlowFrom;
#ifdef HALO_BLEND
    fragColor = vec4(vec3(weight), s.a);
#else
    fragColor = vec4(vec3(weight), 1.0);
#endif
}
