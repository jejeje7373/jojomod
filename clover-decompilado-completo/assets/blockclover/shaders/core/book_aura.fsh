#version 330

// The floating book is already in the opaque depth buffer. The ray ends at the nearest opaque pixel,
// including the book itself. The game uses reverse Z. The hand is drawn afterwards and occludes the pass.
// Each plane's inverse frame (Bases) is worked out once per book on the CPU (CloverBookAura), not per fragment;
// the lab has no such per-plane pass (it blurs the silhouette at quarter size), so there is nothing to mirror there.
uniform sampler2D SceneDepth;
layout(std140) uniform CloverBookAura {
    mat4 ClipFromWorld;
    mat4 WorldFromClip;
    mat4 Back;
    mat4 Front;
    mat4 Leaves[8];
    vec4 LeafMin;    // xyz world bounds, w = isZZeroToOne
    vec4 LeafMax;    // xyz world bounds, w = projected span of the posed book in pixels
    vec4 Controls;   // cast tick, element (fire/wind/lightning/water), strength, reciprocal cover height
    vec4 View;       // distant optical gain, number of turning leaves, target width and height
    vec4 EdgeBeats;
    vec4 RayEye;
    mat4 Bases[10];  // each plane's frame inverted on the CPU (back, front, leaves): plane point to world
};
in vec2 texCoord;
out vec4 fragColor;

#define uEye RayEye.xyz
#define uBack Back
#define uFront Front
#define uLeaves Leaves
#define uLeafMin LeafMin.xyz
#define uLeafMax LeafMax.xyz
#define uLeafCount int(View.y)
#define uDistantGain View.x
#define uTick Controls.x
// Rows 6-9 (plant, ice, smoke, mineral) trace the edition fields 4-7; light (10) stands in the mineral field with its own
// dye; anti-magic and bronze reuse fire and water.
#define uElement (Controls.y > 11.5 ? 2.0 : Controls.y > 9.5 ? 7.0 : Controls.y > 5.5 ? Controls.y - 2.0 : (Controls.y == 5.0 ? 3.0 : (Controls.y == 4.0 ? 0.0 : Controls.y)))
#define uStrength Controls.z
#define uInvHeight Controls.w

#moj_import <blockclover:book_light.glsl>

// Signed pixel distances to the projected paper and board edges. Each ratio is a projected straight
// line / its screen gradient, so it stays finite at shallow angles and has the same width on all sides.
float lineDistance(float line, vec2 gradient) {
    return line * inversesqrt(max(dot(gradient, gradient), 1e-20));
}

void samplePlane(mat4 frame, mat4 basis, vec3 ray, vec3 rayDx, vec3 rayDy, float solid,
                 float boardTol, float rayTol, inout float silhouette, inout float surface) {
    vec3 o = (frame * vec4(uEye, 1.0)).xyz;
    vec3 d = mat3(frame) * ray;
    if (abs(d.z) < 0.000001 || o.z * d.z >= 0.0) return;

    float travel = -o.z / d.z;
    // The frame runs along each board centerline, while thick ceremony folios (up to depth/height 0.61) have deeper outer boards.
    float normalDepth = (solid - travel) * abs(d.z);
    if (normalDepth < -boardTol || solid + rayTol / uInvHeight < travel) return;

    vec3 dx = mat3(frame) * rayDx, dy = mat3(frame) * rayDy;
    vec2 dz = vec2(dx.z, dy.z);
    float flip = sign(d.z);
    vec2 n = o.xy * d.z - o.z * d.xy;
    vec2 gx = o.x * dz - o.z * vec2(dx.x, dy.x);
    vec2 gy = o.y * dz - o.z * vec2(dx.y, dy.y);
    vec2 edges;
    edges.x = max(lineDistance(-flip * n.x, gx), lineDistance(flip * (n.x - d.z), gx - dz));
    edges.y = max(lineDistance(flip * (-n.y - 0.5 * d.z), gy + 0.5 * dz),
                  lineDistance(flip * (n.y - 0.5 * d.z), gy - 0.5 * dz));
    float distancePx = length(max(edges, 0.0)) + min(max(edges.x, edges.y), 0.0);
    if (distancePx > 0.0) {
        // The edge lines of a sheet seen near edge-on almost coincide, so their distances stay near zero along
        // the whole projected plane (a long streak through the book). Outside, measure to the nearest real
        // sheet point projected to the screen instead.
        vec2 hit = o.xy + d.xy * travel;
        vec3 nearest = (basis * vec4(clamp(hit, vec2(0.0, -0.5), vec2(1.0, 0.5)), 0.0, 1.0)).xyz;
        vec4 clip = ClipFromWorld * vec4(nearest, 1.0);
        vec2 ndc = texCoord * 2.0 - 1.0;
        distancePx = clip.w > 1e-4 ? max(distancePx, length((clip.xy / clip.w - ndc) * 0.5 * View.zw)) : 1e6;
    }
    silhouette = min(silhouette, distancePx);
    if (abs(normalDepth) <= boardTol && abs(solid - travel) <= rayTol / uInvHeight) {
        surface = max(surface, 1.0 - smoothstep(-0.5, 0.5, distancePx));
    }
}

vec4 overLayer(vec4 foreground, vec4 background) {
    return foreground + (1.0 - foreground.a) * background;
}

void main() {
    vec2 ndc = texCoord * 2.0 - 1.0;
    // Use a finite point halfway along the projection. The far clip can be an infinite homogeneous
    // direction when the sky clears to zero. Both Vulkan and OpenGL use the game's screenquad UVs.
    vec4 through = WorldFromClip * vec4(ndc, 0.5, 1.0);
    vec3 ray = through.xyz / through.w - uEye;
    float rayLength = length(ray);
    vec3 dir = ray / rayLength;
    vec3 rayDx = dFdx(ray) / rayLength, rayDy = dFdy(ray) / rayLength;
    float depth = texture(SceneDepth, texCoord).r;
    float solid = 1e6;
    if (depth > 0.0) {
        float clipZ = LeafMin.w > 0.5 ? depth : depth * 2.0 - 1.0;
        vec4 hit = WorldFromClip * vec4(ndc, clipZ, 1.0);
        if (abs(hit.w) > 1e-8) solid = length(hit.xyz / hit.w - uEye);
    }

    // A projected plane extends beyond its physical corners. Near a grazing view its mathematical
    // continuation could meet an occluding wall well in front of the book. Bound the entire light
    // pass, including the halo, to the finite book volume on this ray.
    vec2 backSpan = boxSpan((Back * vec4(uEye, 1.0)).xyz, mat3(Back) * dir, DOMAIN_MIN, DOMAIN_MAX);
    vec2 frontSpan = boxSpan((Front * vec4(uEye, 1.0)).xyz, mat3(Front) * dir, DOMAIN_MIN, DOMAIN_MAX);
    vec2 leafSpan = boxSpan(uEye, dir, uLeafMin, uLeafMax);
    if (max(0.0, backSpan.x) >= min(solid, backSpan.y)
            && max(0.0, frontSpan.x) >= min(solid, frontSpan.y)
            && (uLeafCount == 0 || max(0.0, leafSpan.x) >= min(solid, leafSpan.y))) discard;

    float boardGap = length(Bases[0][3].xyz - Bases[1][3].xyz) * uInvHeight;
    float boardTol = clamp(boardGap * 0.14, 0.045, 0.085);
    float rayTol = clamp(boardGap * 0.30, 0.095, 0.22);
    float edge = 1e6, onBook = 0.0;
    samplePlane(Back, Bases[0], dir, rayDx, rayDy, solid, boardTol, rayTol, edge, onBook);
    samplePlane(Front, Bases[1], dir, rayDx, rayDy, solid, boardTol, rayTol, edge, onBook);
    for (int i = 0; i < uLeafCount; ++i) samplePlane(Leaves[i], Bases[2 + i], dir, rayDx, rayDy, solid, 0.045, 0.095, edge, onBook);

    // Gaussian falloff of an opaque edge. The lab obtains its coverage by blurring the silhouette
    // at quarter size. This pass evaluates the projected silhouette directly in the main target.
    float sigma = max(1.3, LeafMax.w * 0.064);
    float wide = 0.5 * exp(-0.5 * (edge / sigma) * (edge / sigma));
    if (edge < 0.0) wide = 1.0 - wide;
    float corePx = clamp(LeafMax.w * 0.004, 0.75, 2.0);
    float core = 1.0 - smoothstep(max(0.0, corePx - 0.5), corePx + 0.5, abs(edge));
    int element = int(Controls.y);
    vec3 tint = element > 5 ? EDITION_TINT[element - 6] : BOOK_TINT[element];
    vec3 rim = element > 5 ? EDITION_RIM[element - 6] : BOOK_RIM[element];
    vec4 wash = vec4(tint, 1.0) * (0.13 * uStrength * onBook);
    // Interior light is limited to real book fragments so painted lettering keeps its contrast.
    float inside = edge < 0.0 ? 1.0 : 0.0;
    vec4 halo = bookHaloColour(wide, core, inside, tint, rim, uStrength);
    halo.a *= mix(1.0, onBook, inside);
    vec4 light = overLayer(vec4(halo.rgb * halo.a, halo.a), wash);
    float front;
    vec4 fog = traceBookVapour(dir, solid, front);
    if (element == 4) fog = bookAntiMagicVapour(fog);
    if (element == 5 && fog.a >= 0.002) fog = bookBronzeVapour(fog);
    if (element == 12 && fog.a >= 0.002) fog = bookAmberVapour(fog);
    else if (element > 5 && fog.a >= 0.002) fog = bookEditionDye(fog, uElement, tint, rim);
    if (fog.a < 0.002) fog = vec4(0.0);
    float lap = 0.46 * (1.0 - smoothstep(0.53, 0.80, wide));
    fragColor = overLayer(fog * mix(1.0, lap, onBook), light);
    if (fragColor.a <= 0.001) discard;
}
