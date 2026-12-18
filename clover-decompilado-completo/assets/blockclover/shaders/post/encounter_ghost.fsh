#version 330
// Same twelve-tap inner rim and three-ring outer glow as tools/labs/fights/js/ghost-presentation.js.
// A shared reverse-Z mask contains every posed visitor. A scissored draw selects its own surface tag.
uniform sampler2D GhostMask;
uniform sampler2D GhostDepth;
uniform sampler2D SceneDepth;
layout(std140) uniform GhostComposite {
    vec4 Body;     // RGB, interior alpha
    vec4 Rim;      // RGB, rim alpha
    vec4 Glow;     // RGB, glow alpha
    vec4 Widths;   // rim px, glow px, minimum interior depth separation in blocks, solitary mask
    vec4 Lens;     // projection depth coefficients, zero-to-one flag, surface tag
};
out vec4 fragColor;

ivec2 bounded(ivec2 p) { return clamp(p, ivec2(0), textureSize(GhostMask, 0) - 1); }
int tagAt(vec4 m) { return ((256 - int(round(m.r * 255.0))) & 255) + 256 * int(round(m.a * 255.0)); }
vec3 sampleTag(ivec2 pixel) {
    vec4 m = texelFetch(GhostMask, bounded(pixel), 0);
    return tagAt(m) == int(Lens.w) ? vec3(1.0, m.gb) : vec3(0.0);
}
// Bilinear samples include only this visitor, including when a nearer visitor overlaps this silhouette.
vec3 surface(vec2 p) {
    if (Widths.w > 0.5) {
        vec4 m = texture(GhostMask, p / vec2(textureSize(GhostMask, 0)));
        return vec3(m.r, m.gb);
    }
    vec2 f = fract(p - 0.5);
    ivec2 q = ivec2(floor(p - 0.5));
    return mix(mix(sampleTag(q), sampleTag(q + ivec2(1, 0)), f.x),
               mix(sampleTag(q + ivec2(0, 1)), sampleTag(q + ivec2(1, 1)), f.x), f.y);
}
float depthAt(vec2 p) { return texelFetch(GhostDepth, bounded(ivec2(floor(p))), 0).r; }
float linearDepth(float d) {
    float ndc = Lens.z > 0.5 ? d : d * 2.0 - 1.0;
    return d == 0.0 ? 1e8 : Lens.y / (ndc + Lens.x);
}
void main() {
    vec2 p = gl_FragCoord.xy;
    vec2 uv = p / vec2(textureSize(GhostMask, 0));
    float scene = texture(SceneDepth, uv).r;
    vec4 center = texelFetch(GhostMask, bounded(ivec2(p)), 0);
    if (Widths.w < 0.5 && tagAt(center) != 0 && tagAt(center) != int(Lens.w)) discard;
    vec2 halfPx = vec2(0.5);
    vec3 mask = 0.25 * (surface(p + halfPx) + surface(p - halfPx)
                     + surface(p + vec2(0.5, -0.5)) + surface(p + vec2(-0.5, 0.5)));
    float cov = clamp(mask.r, 0.0, 1.0);
    vec4 result = vec4(0.0);
    if (cov > 0.0) {
        float depth = depthAt(p);
        if (depth == 0.0) {
            depth = max(max(depthAt(p + vec2(1)), depthAt(p - vec2(1))),
                        max(depthAt(p + vec2(1, -1)), depthAt(p + vec2(-1, 1))));
        }
        if (depth >= scene) {
            float edge = linearDepth(depth) + Widths.z;
            float open = 0.0;
            for (int i = 0; i < 12; i++) {
                float a = float(i) * 0.5235988;
                vec2 q = p + vec2(cos(a), sin(a)) * Widths.x;
                open += max(1.0 - surface(q).r, 0.5 * step(edge, linearDepth(depthAt(q))));
            }
            float rim = clamp(open * (2.2 / 12.0), 0.0, 1.0) * Rim.a;
            float body = Body.a * (1.0 - rim);
            result = vec4(Rim.rgb * rim + Body.rgb * (mask.g / cov) * body, rim + body) * mask.b;
        }
    }
    if (cov < 1.0 && Glow.a > 0.0) {
        float g = 0.0;
        for (int k = 1; k <= 3; k++) for (int j = 0; j < 8; j++) {
            float a = (float(j) + 0.5 * float(k)) * 0.7853982;
            vec2 q = p + vec2(cos(a), sin(a)) * Widths.y * (float(k) / 3.0);
            g += (1.25 - 0.25 * float(k)) * surface(q).b * step(scene, depthAt(q));
        }
        g = clamp(g / 9.0, 0.0, 1.0);
        float glow = g * g * Glow.a * (1.0 - cov);
        result += vec4(Glow.rgb * glow, glow);
    }
    if (result.a <= 0.0) discard;
    // Game's TRANSLUCENT pipeline multiplies the source by alpha when it blends.
    fragColor = vec4(result.rgb / result.a, result.a);
}
