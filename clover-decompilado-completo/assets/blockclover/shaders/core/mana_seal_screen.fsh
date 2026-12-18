#version 330
// Existing arena perimeter cue on the real terrain. Rebuild the surface point in the player's radial frame.
layout(std140) uniform Seal {
    mat4 Unclip;
    vec4 Player; // distance from centre, zero-to-one depth flag
    vec4 Arc;    // radius, half length, half width
    vec4 Tint;
};
uniform sampler2D SealDepth;
in vec2 at;
out vec4 fragColor;

void main() {
    float depth = texelFetch(SealDepth, ivec2(gl_FragCoord.xy), 0).r;
    if (depth <= 0.0) discard;
    vec4 h = Unclip * vec4(at, Player.y > 0.5 ? depth : depth * 2.0 - 1.0, 1.0);
    vec3 p = h.xyz / h.w;
    if (abs(normalize(cross(dFdx(p), dFdy(p))).y) < 0.5) discard;
    vec2 w = vec2(atan(p.x, p.z) * Arc.x / Arc.y, (length(p.xz) - Arc.x) / Arc.z);
    if (abs(w.x) > 1.0 || abs(w.y) > 1.0 || abs(p.y) > 1.0 + 0.6 * distance(p.xz, vec2(0.0, Player.x))) discard;
    vec2 f = 1.0 - smoothstep(vec2(0.0), vec2(1.0), abs(w));
    fragColor = vec4(Tint.rgb, Tint.a * f.x * f.y);
}
