#version 330
// See mana_seal.vsh. Textures are read by texel (texelFetch), so the look never depends on the sampler.
layout(std140) uniform Seal {
    mat4 Clip;
    mat4 Unclip;
    vec4 Cam;
    vec4 Clock;
    vec4 Fit;
    vec4 A, B, C, D;
    vec4 Ripple;
    vec4 Ring;
    vec4 Tint;
    vec4 Outline[16];
};
uniform sampler2D SealMap;
in vec3 at;
in vec4 info;
out vec4 fragColor;

float camFade() { return clamp(distance(at, Cam.xyz) / Cam.w, 0.0, 1.0); }
ivec2 wrap(vec2 texel, vec2 size) { return ivec2(mod(texel, size)); }

void main() {
    int part = int(Clock.w);
    if (part == 0) {   // B = texture size, rows per level
        float row = (floor(info.z + 0.5) - 1.0) * B.z + clamp(floor(info.y), 0.0, B.z - 1.0);
        float a = camFade() * B.w;
        if (a < 0.005) discard;
        fragColor = vec4(texelFetch(SealMap, wrap(vec2(floor(info.x), row), B.xy), 0).rgb, a);
    } else if (part == 1) {
        vec4 c = texelFetch(SealMap, ivec2(clamp(floor(info.xy), vec2(0.0), B.xy - 1.0)), 0);
        float a = camFade() * B.w;
        if (c.a < 0.5 || a < 0.005) discard;
        fragColor = vec4(c.rgb, a);
    } else if (part == 2) {   // B.w = the alpha below which a texel is dropped (depth pass 0.08, colour pass 0.004); D.w = fade length at the mist's ends
        vec4 c = texelFetch(SealMap, ivec2(floor(info.xy)), 0);
        float a = info.z * mix(1.0, mix(1.0, A.y, smoothstep(A.z, A.w, at.y)), info.w) * camFade();
        a *= smoothstep(0.0, D.w, min(at.x + Fit.x * 0.5 + Fit.z, Fit.x * 0.5 + Fit.w - at.x));
        if (c.a < 0.5 || a < B.w) discard;
        fragColor = vec4(c.rgb, a);
    } else if (part == 3) {   // B = tile size, wing heights; C = ramp heights; D = ramp alphas, ripple half band (blocks); Tint = sheet fade distances, grazing fade
        vec2 px = floor(at.xy * 16.0);
        float col = A.w > 0.0 ? floor(info.x * 16.0) : px.x + A.y;
        float up = px.y + A.y - floor(Clock.y * A.x * 16.0);   // rows above the image's bottom row
        vec4 c = texelFetch(SealMap, wrap(vec2(col, B.y - 1.0 - mod(up, B.y)), B.xy), 0);
        float a = at.y < C.x ? mix(D.x, D.y, at.y / C.x) : mix(D.y, D.z, clamp((at.y - C.x) / (C.y - C.x), 0.0, 1.0));
        if (A.w > 0.0) a *= (1.0 - info.x / A.w) * (1.0 - smoothstep(0.55, 1.0, at.y / mix(B.z, B.w, info.x / A.w)));
        float k = abs(distance((px + 0.5) / 16.0, Ripple.xy) - Ripple.z) < D.w ? Ripple.w : 0.0;
        vec3 eye = Cam.xyz - at;
        float normalDistance = abs(eye.z);
        float sheetFade = smoothstep(Tint.x, Tint.y, normalDistance) * smoothstep(Tint.z, Tint.w, normalDistance / max(length(eye), 0.001));
        fragColor = vec4(mix(c.rgb, Ring.rgb, k), (a * c.a + Ring.a * k) * sheetFade);
    } else if (part == 4) {   // A = alpha, power
        float facing = max(0.0, dot(normalize(info.xyz), normalize(Cam.xyz - at)));
        fragColor = vec4(Tint.rgb, A.x * pow(facing, A.y) * camFade());
    } else {
        fragColor = info;
    }
}
