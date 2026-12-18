#version 330

in vec2 local;
flat in vec4 billow;
flat in vec4 pigment;
flat in vec3 lobe0;
flat in vec3 lobe1;
flat in vec3 lobe2;
flat in vec3 lobe3;
flat in vec3 lobe4;
out vec4 fragColor;

// A small relief painted on the puff. The value and the slope use the same four corners.
vec3 relief(vec2 p) {
    ivec2 cell = ivec2(floor(p));
    uvec4 h = uvec4(cell.x) + uvec4(0, 1, 0, 1) + 163u * (uvec4(cell.y) + uvec4(0, 0, 1, 1));
    h = (h ^ (h >> 16u)) * 0x7feb352du;
    h = (h ^ (h >> 15u)) * 0x846ca68bu;
    vec4 v = vec4(h >> 16u) / 65535.0;
    vec2 a = fract(p);
    vec2 t = a * a * (3.0 - 2.0 * a);
    vec2 row = mix(v.xz, v.yw, t.x);
    vec2 slope = vec2(mix(v.y - v.x, v.w - v.z, t.y), row.y - row.x);
    return vec3(mix(row.x, row.y, t.y) - 0.5, slope * (6.0 * a * (1.0 - a)));
}

void shadeLobe(vec2 p, vec3 shape, inout float density, inout float lit) {
    vec2 d = p - shape.xy;
    float lobe = (shape.z - dot(d, d)) * 1.55;
    if (lobe > density) {
        density = lobe;
        lit = d.y * 0.25 - d.x * 0.16 + 0.075 * p.y + 0.03;
    }
}

void main() {
    // Sample one block texel at a time. Rolling scallops around a shared core break up as the ash cools.
    float pixels = billow.x * 16.0;
    vec2 cell = floor(local * pixels);
    vec2 p = (cell + 0.5) / pixels;
    if (dot(p, p) > 1.0) discard;
    float age = billow.y;
    float density = 0.32 - dot(p, p);
    float lit = 0.08 * p.y - 0.09 * p.x - 0.085 * dot(p, p);
    shadeLobe(p, lobe0, density, lit);
    shadeLobe(p, lobe1, density, lit);
    shadeLobe(p, lobe2, density, lit);
    shadeLobe(p, lobe3, density, lit);
    shadeLobe(p, lobe4, density, lit);
    if (density < -0.12) discard;

    // The texels travel with the puff. Keep the small rolls and checker runs out of the far view.
    float detail = billow.w;
    vec2 phase = vec2(0.71, -0.53) * billow.z;
    vec3 folds = relief(cell / 11.0 + phase);
    if (detail > 0.0) folds += 0.65 * detail * relief(cell / 4.5 - phase);
    float check = (mod(cell.x + cell.y, 2.0) - 0.5) * 0.5 * detail;
    float edge = density + (0.11 + 0.065 * detail) * folds.x - 0.015;
    float coverage = clamp(edge / (0.042 + 0.082 * age), 0.0, 1.0);
    // Lotus's eight coverage steps are local. The entire cloud still fades continuously.
    float alpha = floor(coverage * 8.0 + 0.5 + check) / 8.0;
    if (alpha == 0.0) discard;
    float light = lit + dot(folds, vec3(0.14, 0.080, -0.095));
    float tone = clamp(floor(3.9 + 16.0 * light + check * 0.65), 0.0, 7.0);
    fragColor = vec4(pigment.rgb + (tone - 3.5) * 0.039, pigment.a * alpha);
}
