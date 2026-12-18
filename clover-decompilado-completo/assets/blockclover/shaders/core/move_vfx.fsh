#version 330
#moj_import <blockclover:lotus_door.glsl>
#moj_import <blockclover:defender_sightline.glsl>

// Move VFX texels: FRAG of tools/labs/moves/js/pixel-render.js line for line (st arrives v-down, so the lab's
// 1 - vUv.y flip is already applied). GLOW_PASS: the glow mask (only the hot steps in colour, the rest black).

uniform sampler2D VfxSheet;
uniform sampler2D VfxPalette;

in vec2 vfxSt;
in vec3 vfxView;
in vec3 vfxEye;
flat in vec4 vfxFrame;
flat in vec4 vfxPal;
flat in vec4 vfxDis;
flat in float vfxGlowFrom;
flat in vec4 vfxCutA;
flat in vec4 vfxCutB;

out vec4 fragColor;

// move-core.js hash32 (Math.imul wraps as uint multiplication does)
uint vfxHash(uint a, uint b, uint c) {
    uint h = (a * 0x27d4eb2du) ^ (b * 0x165667b1u) ^ (c * 0x9e3779b1u);
    h = (h ^ (h >> 15u)) * 0x85ebca6bu;
    h = (h ^ (h >> 13u)) * 0xc2b2ae35u;
    return h ^ (h >> 16u);
}

const float BAYER[16] = float[16](0., 8., 2., 10., 12., 4., 14., 6., 3., 11., 1., 9., 15., 7., 13., 5.);

float waterGrain(vec3 cell) {
    vec3 p = fract(cell * vec3(.1031, .1030, .0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

// ---- clash contacts (D-168; CloverVfxLook, tools/labs/moves/js/clash-main.js and clash-stage.js TINTS)
float clashHash(int i, int seed) {
    return float(vfxHash(uint(i + 1), uint(seed), 0u)) / 4294967296.0;
}

// clash-main.js teeth(): a jagged offset round the doorway's edge, zero at both feet
float clashTeeth(float th, int n, int seed) {
    float t = th / 3.14159265 * float(n);
    int i = int(floor(t));
    float a = i <= 0 || i >= n ? 0.0 : clashHash(i, seed) * 2.0 - 1.0;
    float b = i + 1 <= 0 || i + 1 >= n ? 0.0 : clashHash(i + 1, seed) * 2.0 - 1.0;
    return mix(a, b, t - float(i));
}

float clashNorm(float a, float m, float w, float h) {
    return pow(pow(abs(a / w), 2.4) + pow(m / h, 2.4), 1.0 / 2.4);
}

// 0: drawn as it is; 1: cut away; 2: frozen (frost holds the colour)
int clashCut(vec3 pos, out vec3 frost) {
    frost = vec3(0.0);
    if (vfxCutB.w == 0.0 || vfxCutB.w <= -3.0) return 0;   // none, or eye clearance handled after texel fetch
    if (vfxCutB.w == -1.0) return dot(vfxCutA.xyz, pos) + vfxCutA.w < 0.0 ? 1 : 0;   // a clip plane: one side of a cut spell
    if (vfxCutB.w == -2.0) {
        // a Ground Freeze cut off by a patch (ClashRules.waveReach): A the cast's origin and the patch's centre (x, z), B.x its
        // radius, B.y 1 when the wave stops at its far edge (a tie), 0 at its near edge
        vec2 d = pos.xz - vfxCutA.xy;
        float len = length(d);
        if (len < 1e-4) return 0;
        vec2 dir = d / len, c = vfxCutA.zw - vfxCutA.xy;
        float along = dot(c, dir), across = c.x * dir.y - c.y * dir.x, h2 = vfxCutB.x * vfxCutB.x - across * across;
        if (h2 <= 0.0 || along + sqrt(h2) <= 0.0) return 0;
        float stop = vfxCutB.y > 0.5 ? along + sqrt(h2) : max(0.0, along - sqrt(h2)), a = atan(d.x, d.y);
        return len > stop + 0.14 * sin(a * 41.0) + 0.08 * sin(a * 97.0 + 1.0) ? 1 : 0;   // a melted, uneven edge
    }
    // the Nest's frozen breach (clash-main.js paintBreach): A the dome's centre and the breach's azimuth, B half its width,
    // how far the doorway has broken open (0..1), the height the frost stands to, the skin's radius
    vec3 p = pos - vfxCutA.xyz;
    float r = length(p.xz), high = 3.1;
    if (r < 0.7 * vfxCutB.w || p.y >= vfxCutB.z) return 0;
    float da = atan(p.x, p.z) - vfxCutA.w;
    da = atan(sin(da), cos(da));
    // one frost texel per eighth of a block (two skin texels)
    float a = (floor(da * r * 8.0) + 0.5) / 8.0, m = (floor(max(p.y, 0.0) * 8.0) + 0.5) / 8.0, wide = vfxCutB.x;
    if (abs(a) > wide + 2.0 || m > high + 2.0) return 0;
    float th = atan(m, a), g = max(vfxCutB.y, 0.01);
    float outer = clashNorm(a, m, wide + 0.85, high + 0.85) - 0.09 * clashTeeth(th, 15, 3);
    if (outer >= 1.0) return 0;
    float inner = clashNorm(a, m, wide, high) - 0.26 * clashTeeth(th, 11, 7);
    if (vfxCutB.y > 0.0 && clashNorm(a, m, wide * g, high * g) - 0.26 * clashTeeth(th, 11, 7) < 1.0) return 1;
    // frost plates between pale crack lines, paler in the strip and white at the broken lip and the rim
    vec2 cell = vec2(a, m) * 2.3 + 0.35 * vec2(sin(m * 3.1), sin(a * 2.7));
    vec2 edge = abs(fract(cell) - 0.5);
    float tone = floor(clashHash(int(floor(cell.x)) * 57 + int(floor(cell.y)), 5) * 3.0) / 2.0;
    vec3 pale = vec3(232.0, 244.0, 251.0) / 255.0;
    frost = mix(vec3(126.0, 182.0, 222.0) / 255.0, vec3(184.0, 220.0, 243.0) / 255.0, tone);
    if (inner < 1.0) frost = mix(frost, pale, 0.3);
    if (max(edge.x, edge.y) > 0.44 || (inner >= 1.0 && inner < 1.06) || outer > 0.95) frost = pale;
    return 2;
}

void main() {
    if (openSmokeDoor(vfxView)) discard;
    vec3 clashFrost;
    int clash = clashCut(vfxView, clashFrost);
    if (clash == 1) discard;
    if (vfxPal.w == -103.0) {
        vec3 cell = floor((vfxView-vfxFrame.xyz)*16.0);
        float fleck = waterGrain(cell), edge = vfxSt.x;
        if (edge > .82+.22*fleck || edge < .09*(1.-fleck)) discard;
        vec3 c = mix(vec3(.075,.25,.52), vfxPal.rgb, smoothstep(.05,.28,edge+.15*fleck));
        float band = floor((.64*waterGrain(floor(cell*.5))+.36*fleck)*4.)/3.;
        c = mix(c*vec3(.77,.88,.95), c, band);
        c = mix(c,vec3(.86,.97,1.),.54*step(.42,band)*smoothstep(.49,.85,edge));
#ifdef GLOW_PASS
        c *= smoothstep(.73,.95,c.r);
#endif
        fragColor = vec4(c,vfxDis.x);
        return;
    }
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
    float cut = 0.5;
    if (vfxDis.w >= 0.0 && (vfxPal.w == -100.0 || vfxPal.w == -101.0)) {
        vec4 next = texelFetch(VfxSheet, ivec2(vfxPal.xy) + tx, 0);
        float alpha = mix(s.a, next.a, vfxPal.z);
        s = vec4(alpha > 0.0 ? mix(s.rgb*s.a, next.rgb*next.a, vfxPal.z) / alpha : vec3(0.0), alpha);
        cut = 0.06 + 0.88 * float(vfxHash(uint(tx.x), uint(tx.y), 77u)) / 4294967296.0;
    }
    if (vfxDis.w >= 0.0 && vfxPal.w <= -101.0) s.rgb *= vec3(0.69, 0.86, 0.96);
    int tint = (rt >> 10) & 3;
    if (tint != 0 && vfxDis.w >= 0.0) {   // a move's own sheet recoloured per texel (clash-stage.js TINTS gold, dark, ice)
        float l = dot(s.rgb, vec3(0.299, 0.587, 0.114));
        if (tint == 1) s.rgb = l < 0.55 ? mix(s.rgb, vec3(214.0, 34.0, 22.0) / 255.0, 0.5) : mix(s.rgb, vec3(255.0, 206.0, 84.0) / 255.0, vec3(0.4, 0.45, 0.4));
        else if (tint == 2) s.rgb = vec3(14.0 + 150.0 * l * l * l, 8.0 + 14.0 * l * l, 12.0 + 22.0 * l * l) / 255.0;
        else s.rgb = mix(s.rgb, vec3(122.0 + 133.0 * l, 172.0 + 83.0 * l, 208.0 + 47.0 * l) / 255.0, 0.8);
    }
    if (clash == 2) s = vec4(clashFrost, 1.0);   // the frozen strip is whole ice, over the skin's own gaps
#ifdef BLEND
    if (s.a < 0.004) discard;   // a blended sheet (texture record "blend"): the texel keeps its own alpha
#else
    if (s.a < cut) discard;
#endif
    float eyeFade = float((rt >> 16) & 255) / 16.0;
    if (eyeFade > 0.0 && float(vfxHash(uint(tx.x), uint(tx.y), 91u))/4294967296.0 >
            smoothstep(0.35*eyeFade, eyeFade, length(vfxView))) discard;
    if (vfxCutB.w == -4.0) {
        // Garden's newly reached defender. Keep the authored radial fade and clear the adjacent
        // stalk only where it screens the caster. All positions are camera-relative world blocks.
        vec3 feet = vfxCutA.xyz;
        float fade = vfxCutA.w, dist = length(vfxView);
        float keep = smoothstep(0.80 * fade, fade, dist);
        float fraction = dot(vfxView.xz, feet.xz) / max(dot(feet.xz, feet.xz), 0.0001);
        if (fraction > 0.0 && fraction < 1.0) {
            float lateral = length(vfxView.xz - fraction * feet.xz);
            vec2 vertical = fraction * (feet.y + vec2(0.0, vfxCutB.y));
            float pixel = vfxCutB.z;
            float outside = max(lateral - fraction * vfxCutB.x,
                    max(vertical.x - vfxView.y, vfxView.y - vertical.y));
            float edge = smoothstep(pixel, 3.0 * pixel, outside);
            // Retain distant smoke behind the near stalk and the fringe around the body.
            keep = min(keep, max(edge, smoothstep(2.4 * fade, 3.0 * fade, dist)));
        }
        if (keep <= 0.0 || (keep < 1.0 && float(vfxHash(uint(tx.x), uint(tx.y), 91u)) / 4294967296.0 > keep)) discard;
    }
    if (vfxCutB.w == -3.0) {
        // pixel-render.js CULL_NEAR (vfxCutB.x), RECIPIENT_EYE_FADE (vfxCutA.x) and DEFENDER_SIGHTLINE (vfxCutA.yzw)
        if (vfxCutB.x > 0.0 && dot(vfxView, vfxView) < vfxCutB.x) discard;
        float dist = length(vfxView);
        if (vfxCutA.x > 0.0) {
            float keep = smoothstep(0.80 * vfxCutA.x, vfxCutA.x, dist);
            if (keep <= 0.0 || (keep < 1.0 && float(vfxHash(uint(tx.x), uint(tx.y), 91u)) / 4294967296.0 > keep)) discard;
        }
        if (vfxCutA.z > 0.0) {
            float keep = defenderSightlineKeep(vfxEye, dist, vfxCutA.yzw);
            if (keep < (0.5 + float(vfxHash(uint(tx.x), uint(tx.y), 317u))) / 4294967296.0) discard;
        }
    }
    if ((rt & 8) != 0) {   // near fade (faces: back ribbons): gone within 0.4 blocks of the camera, whole from 1.2
        float f = clamp((length(vfxView) - 0.4) / 0.8, 0.0, 1.0);
#ifdef BLEND
        s.a *= f;
        if (s.a < 0.004) discard;
#else
        if (f < 0.5) discard;
#endif
    }
    if (vfxDis.x > 0.0 && float(vfxHash(uint(tx.x), uint(tx.y), uint(vfxDis.y))) / 4294967296.0 < vfxDis.x) discard;
    if (vfxDis.w >= 0.0) {
#ifdef GLOW_PASS
        vec3 glow = dot(s.rgb, vec3(0.299, 0.587, 0.114)) < vfxDis.w ? vec3(0.0) : s.rgb;
#ifdef BLEND
        fragColor = vec4(glow, s.a);
#else
        fragColor = vec4(glow, 1.0);
#endif
#elif defined(BLEND)
        fragColor = s;
#else
        fragColor = vec4(s.rgb, 1.0);
#endif
        return;
    }
    int idx = int(floor(s.r * 5.0 + 0.5));
    int sh = int(vfxPal.w);
    if (idx > 0 && sh != 0) idx = clamp(idx - sh, 1, 5);
    float b = (BAYER[(tx.x & 3) + (tx.y & 3) * 4] + 0.5) / 16.0;
    int row = int(b < vfxPal.z ? vfxPal.y : vfxPal.x);
    vec3 c = texelFetch(VfxPalette, ivec2(idx, row), 0).rgb;
#ifdef GLOW_PASS
    c = float(idx) >= floor(vfxGlowFrom) ? c : vec3(0.0);
#endif
    fragColor = vec4(c, 1.0);
}
