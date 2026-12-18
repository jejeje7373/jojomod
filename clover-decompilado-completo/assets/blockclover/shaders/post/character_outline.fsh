#version 330

// The character outline (D-017, D-018; docs/systems/CHARACTER_RENDERING.md, "Outline"): EDGE_FRAG of
// tools/labs/character/js/edges.js transcribed line for line (reference: CharacterOutlineRules, pinned to the lab's
// golden), on the game's reverse-Z depth, plus one game-only step: a line pixel whose scene depth is nearer than the
// model pixel drawing it is dropped, so blocks in front hide the line.

uniform sampler2D CharacterDepthSampler;
uniform sampler2D CharacterColorSampler;
uniform sampler2D MainDepthSampler;

layout(std140) uniform CharacterOutline {
    vec4 OutlineSize;   // frame width, height (px), line width (px), minGap (blocks)
    vec4 OutlineDepth;  // x: 1 when depth is stored 0..1 (zero-to-one clip), 0 when -1..1. y: occlusion tolerance (blocks)
    vec4 Lens;          // focal x/y and depth coefficients BEFORE bob/hurt tilt is composed into the projection
};

in vec2 texCoord;

out vec4 fragColor;

#define MAXR 8
#define SLOPE 2.0

// a depth sample -> distance along the view axis (blocks), from the level's projection
float linearDepth(float d) {
    float ndc = OutlineDepth.x > 0.5 ? d : d * 2.0 - 1.0;
    return Lens.w / (ndc + Lens.z);
}

// the view position of a character pixel; false for nothing drawn (cleared to 0: reverse-Z) or outside the frame
bool positionAt(ivec2 q, out vec3 pos) {
    ivec2 hi = ivec2(OutlineSize.xy);
    if (q.x < 0 || q.y < 0 || q.x >= hi.x || q.y >= hi.y) return false;
    float d = texelFetch(CharacterDepthSampler, q, 0).r;
    if (d <= 0.0) return false;
    float z = linearDepth(d);
    vec2 ndc = (vec2(q) + 0.5) / OutlineSize.xy * 2.0 - 1.0;
    vec2 scale = vec2(1.0 / Lens.x, 1.0 / Lens.y);
    pos = vec3(ndc * scale * z, -z);
    return true;
}

// the step along +axis on P's surface (surfaceNeighbour): false when both sides are background
bool tangent(ivec2 p, vec3 c, ivec2 axis, out vec3 t) {
    vec3 a1, a2, b1, b2;
    bool ha1 = positionAt(p - axis, a1), ha2 = positionAt(p - 2 * axis, a2);
    bool hb1 = positionAt(p + axis, b1), hb2 = positionAt(p + 2 * axis, b2);
    if (!ha1 && !hb1) return false;
    if (!ha1) { t = b1 - c; return true; }
    if (!hb1) { t = c - a1; return true; }
    float ea = ha2 ? abs(2.0 * a1.z - a2.z - c.z) : abs(a1.z - c.z);
    float eb = hb2 ? abs(2.0 * b1.z - b2.z - c.z) : abs(b1.z - c.z);
    t = ea <= eb ? c - a1 : b1 - c;
    return true;
}

const ivec2 crossTap[4] = ivec2[4](ivec2(-1, 0), ivec2(1, 0), ivec2(0, -1), ivec2(0, 1));

float sceneDepth(ivec2 pixel) {
    return texture(MainDepthSampler, (vec2(pixel) + 0.5) / OutlineSize.xy).r;
}

// Filtering stays inside the isolated lit mesh. The scene, including any pack history, never supplies ink.
vec3 surfaceInk(ivec2 winner, float z) {
    vec3 sum = texelFetch(CharacterColorSampler, winner, 0).rgb * 4.0;
    float weight = 4.0;
    float gap = max(OutlineSize.w, 4.0 * z / (abs(Lens.y) * OutlineSize.y));
    for (int i = 0; i < 4; ++i) {
        ivec2 pixel = winner + crossTap[i];
        vec3 q;
        if (positionAt(pixel, q) && abs(-q.z - z) <= gap) {
            sum += texelFetch(CharacterColorSampler, pixel, 0).rgb;
            weight += 1.0;
        }
    }
    vec3 rgb = sum / weight;
    float peak = max(rgb.r, max(rgb.g, rgb.b));
    float saturation = (peak - min(rgb.r, min(rgb.g, rgb.b))) / max(peak, 1e-5);
    vec3 ink = max(vec3(0.0), peak - (peak - rgb) * 1.22);
    return ink * (min(0.30, 0.36 * peak) / max(peak, 1e-5))
            * mix(vec3(0.82, 0.89, 1.0), vec3(1.0), smoothstep(0.04, 0.20, saturation));
}

void main() {
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec3 c = vec3(0.0, 0.0, -1.0);
    bool model = positionAt(p, c);
    vec3 n = vec3(0.0, 0.0, 1.0);
    if (model) {
        vec3 toCamera = normalize(-c);
        vec3 tx = vec3(0.0), ty = vec3(0.0);
        n = toCamera;
        if (tangent(p, c, ivec2(1, 0), tx) && tangent(p, c, ivec2(0, 1), ty)) {
            n = normalize(cross(tx, ty));
            if (dot(n, toCamera) < 0.0) n = -n;
        }
    }
    float width = OutlineSize.z;
    float minGap = OutlineSize.w;
    // the width one pixel covers at P's depth (footprint)
    float fp = 2.0 * (1.0 / Lens.y) * -c.z / OutlineSize.y;
    float nearest = width + 1.0;
    ivec2 winner = p;
    float coverZ = 0.0;
    int r = int(min(float(MAXR), ceil(width + 1.0)));
    for (int dy = -r; dy <= r; dy++) {
        for (int dx = -r; dx <= r; dx++) {
            if (dx == 0 && dy == 0) continue;
            float d = length(vec2(dx, dy));
            if (d >= width + 1.0 || d > nearest) continue;
            vec3 q;
            if (!positionAt(p + ivec2(dx, dy), q)) continue;
            if (!model || dot(n, q - c) > max(minGap, SLOPE * d * fp)) {
                if (d < nearest || -q.z < coverZ) {
                    nearest = d;
                    winner = p + ivec2(dx, dy);
                    coverZ = -q.z;
                }
            }
        }
    }
    if (nearest >= width + 1.0) discard;
    // the scene in front of the line hides it (game only: the lab has nothing in front of its models)
    float scene = sceneDepth(p);
    if (scene > 0.0 && linearDepth(scene) < coverZ - OutlineDepth.y) discard;
    vec3 ink = surfaceInk(winner, coverZ);
    if (OutlineDepth.z > 0.5) ink = pow(ink, vec3(2.2)); // scene-linear pack colour before tone mapping
    fragColor = vec4(ink, clamp(width + 1.0 - nearest, 0.0, 1.0));
}
