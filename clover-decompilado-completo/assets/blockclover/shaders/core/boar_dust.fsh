#version 330

// Boar rush dust: every card is cut into 16 texels a block and each texel is a ray into a real lumpy body (a core and
// five lobes that roll about the axis across the boar's travel), so the masses have depth, crease where they meet,
// cut into each other and the world, and are lit by one world light: tone bands from the light alone, a narrow lit
// crown, and each lobe's shadow on the lobes behind it, so the lobes read apart from any side, above and behind too.
// Late in its life a mass comes apart: the core
// goes first, the lobes drift out as curls and break up in chunks. Cutout, no alpha: the pixel-VFX style (D-032).

layout(std140) uniform CloverVfx {
    mat4 VfxViewProj;
    vec4 VfxDepth;
};

in vec2 dustAt;
flat in vec3 dustMid;
flat in vec3 dustRight;
flat in vec3 dustUp;
flat in vec3 dustBack;
flat in vec4 dustShape;
flat in vec4 dustAxis;
flat in vec4 dustTint;

out vec4 fragColor;

const float TEXEL = 1.0 / 16.0;
const vec3 LIGHT = vec3(-0.45, 0.72, 0.52);   // the world's one light: above and well to one side (unit)

uint dustHash(uint a, uint b, uint c) {
    uint h = (a * 0x27d4eb2du) ^ (b * 0x165667b1u) ^ (c * 0x9e3779b1u);
    h = (h ^ (h >> 15u)) * 0x85ebca6bu;
    h = (h ^ (h >> 13u)) * 0xc2b2ae35u;
    return h ^ (h >> 16u);
}

float dustRnd(uint a, uint b) {
    return float(dustHash(a, b, uint(dustShape.z)) >> 8u) / 16777216.0;
}

float ease(float a, float b, float x) {   // smoothstep with a < b, spelled out (strict drivers)
    float t = clamp((x - a) / (b - a), 0.0, 1.0);
    return t * t * (3.0 - 2.0 * t);
}

void writeDepth(vec3 p) {
    vec4 clip = VfxViewProj * vec4(p, 1.0);
    float z = clip.z / clip.w;
    gl_FragDepth = clamp(VfxDepth.x > 0.5 ? z : z * 0.5 + 0.5, 0.0, 1.0);
}

vec3 tone(int idx) {
    float m = idx <= 0 ? 0.50 : idx == 1 ? 0.66 : idx == 2 ? 0.83 : idx == 3 ? 1.0 : 1.13;
    vec3 c = dustTint.rgb * m;
    if (idx <= 1) c *= vec3(1.0, 0.92, 0.90);                        // shadows lean to earth
    if (idx >= 4) c = mix(c, vec3(dustTint.a), 0.22) * vec3(1.02, 1.0, 0.95);   // the lit crown leans to warm white
    return c;
}

void main() {
    ivec2 tx = ivec2(floor(dustAt / TEXEL));
    vec2 q = (vec2(tx) + 0.5) * TEXEL;
    float kind = dustShape.w;

    if (kind > 1.5) {
        // a speed streak: a thin pale dash that tapers to its tail and thins from the tail as it ages
        float len = dustAxis.w;
        float along = (q.x + len) / (2.0 * len);   // 0 tail .. 1 head
        float gone = dustShape.y;
        if (along < gone * 0.85) discard;
        float body = (along - gone * 0.85) / max(0.05, 1.0 - gone * 0.85);
        if (tx.y != 0 && (tx.y != -1 || body < 0.5)) discard;   // one texel, two toward the head
        if (body < 0.3 && ((tx.x & 1) == 0)) discard;
        fragColor = vec4(dustTint.rgb * (tx.y == 0 ? 0.90 : 0.70), 1.0);
        gl_FragDepth = gl_FragCoord.z;
        return;
    }

    float R = dustShape.x / (kind > 0.5 ? 1.0 : 1.6);
    float u = dustShape.y;
    float best = -1.0e9, second = -1.0e9;
    vec3 normal = vec3(0.0);
    vec3 local = vec3(0.0);
    int hit = -1;
    vec4 lobes[6];
    int count = kind > 0.5 ? 1 : 6;
    // the roll's frame: across the travel, along it, up
    vec3 along = dustAxis.xyz;
    vec3 across = vec3(-along.z, 0.0, along.x);
    float part = ease(0.5, 1.0, u);
    for (int i = 0; i < 6; i++) {
        if (i >= count) break;
        vec3 c = vec3(0.0);
        float r = R;
        if (kind < 0.5) {
            if (i == 0) {
                r = R * 0.66 * (1.0 - ease(0.5, 0.86, u));
            } else {
                float h = dustRnd(uint(i), 7u);
                float a = dustAxis.w + 6.2831853 * (float(i) + 0.6 * h) / 5.0;
                float out1 = R * (0.40 + 0.12 * h + 0.55 * part);
                float side = R * (dustRnd(uint(i), 9u) - 0.5) * (0.9 + 0.8 * part);
                c = along * (cos(a) * out1) + vec3(0.0, sin(a) * out1, 0.0) + across * side;
                r = R * (0.50 + 0.16 * dustRnd(uint(i), 11u)) * (1.0 - 0.8 * ease(0.62 + 0.2 * h, 1.0, u));
            }
        }
        lobes[i] = vec4(c, r < 0.5 * TEXEL ? 0.0 : r);
        if (r < 0.5 * TEXEL) continue;
        vec2 cq = vec2(dot(c, dustRight), dot(c, dustUp));
        float cz = -dot(c, dustBack);
        vec2 d = q - cq;
        float dd = r * r - dot(d, d);
        if (dd <= 0.0) continue;
        float zs = sqrt(dd);
        float z = cz + zs;
        vec3 n = (dustRight * d.x + dustUp * d.y - dustBack * zs) / r;
        if (kind < 0.5 && part > 0.0) {
            // break-up in chunks of three texels, fixed to the lobe so they roll with it
            ivec3 cell = ivec3(floor(n * r / (3.0 * TEXEL) + 64.0));
            float chunk = float(dustHash(uint(cell.x) + uint(i) * 131u, uint(cell.y), uint(cell.z) + uint(dustShape.z)) >> 8u) / 16777216.0;
            if (chunk < part * part * 0.95) continue;
        }
        if (z > best) {
            second = best;
            best = z;
            normal = n;
            local = c + n * r;
            hit = i;
        } else if (z > second) {
            second = z;
        }
    }
    if (best < -1.0e8) discard;

    float lit = dot(normal, LIGHT);
    if (kind > 0.5) {
        fragColor = vec4(dustTint.rgb * (lit > 0.24 ? 0.62 : 0.46), 1.0);
    } else {
        // even bands of the light; the crown is only the cap that faces it
        float t = clamp((lit + 0.5) / 0.35, 0.0, 4.99);
        int idx = int(floor(t));
        // two tones meet in a short checker run on the shadow side (the crown is a small solid cap)
        if (idx > 0 && idx < 4 && t - float(idx) < 0.3 && ((tx.x + tx.y) & 1) == 0) idx -= 1;
        // a crease where two lobes meet
        if (best - second < 1.25 * TEXEL && idx > 0) idx -= 1;
        // a lobe between this texel and the light shades it
        for (int j = 0; j < 6; j++) {
            if (j == hit || lobes[j].w <= 0.0) continue;
            vec3 oc = local - lobes[j].xyz;
            float toward = dot(oc, LIGHT);
            float rr = lobes[j].w * 0.9;
            if (toward < 0.0 && dot(oc, oc) - toward * toward < rr * rr) {
                if (idx > 0) idx -= 1;
                break;
            }
        }
        fragColor = vec4(tone(idx), 1.0);
    }
    writeDepth(dustMid + dustRight * q.x + dustUp * q.y - dustBack * best);
}
