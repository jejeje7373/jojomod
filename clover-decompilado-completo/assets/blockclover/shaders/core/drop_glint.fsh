#version 330

// Enemy drop glint: the sign on a trophy lying on the ground. Crisp parts are cut into 16 texels a block (D-032) in
// tones of the item's colour, never white: a four-point sparkle whose points and diagonal sparks grow and shrink in
// steps, a two-texel beam that breaks up toward its top with bright bands and motes climbing it, and the landing's
// ground ring. The light round them is a soft, smooth glow in the item's colour, added to the scene, that ends inside
// its card. Output is premultiplied (blend ONE, ONE_MINUS_SRC_ALPHA): alpha 1 covers, alpha 0 adds. Written to run as
// GLSL ES 3.00 too (the lab): no implicit casts.

in vec2 glintAt;
flat in vec4 glintShape;
flat in vec4 glintExtra;
flat in vec4 glintTint;

out vec4 fragColor;

const float TEXEL = 1.0 / 16.0;
const float BAYER[16] = float[16](0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0, 3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0);
const vec3 IVORY = vec3(1.0, 0.95, 0.80);

float dither(int x, int y) {
    return (BAYER[(x & 3) + 4 * (y & 3)] + 0.5) / 16.0;
}

// 0 nothing, 1 the lit tone, 2 the item's colour
int starTone(ivec2 c, int arm, float tw) {
    ivec2 a = abs(c);
    int s = a.x + a.y;
    if (a.x * a.y <= 2 && s <= arm) return (arm > 2 && s >= arm - 1) ? 2 : 1;   // the four points, waisted to the middle
    int spark = tw > 0.7 ? 3 : tw > 0.4 ? 2 : 0;                                // the diagonal sparks at the peak
    return (a.x == a.y && a.x <= spark) ? 2 : 0;
}

void main() {
    vec2 q = glintAt;
    vec2 n = q * glintExtra.z / glintShape.xy;   // -1..1 across the card
    float kind = glintShape.w;
    float seed = glintExtra.x;
    float t = glintExtra.y;
    vec3 tint = glintTint.rgb;
    vec3 pale = mix(tint, IVORY, 0.72);
    vec3 colour = vec3(0.0);
    float glow = 0.0;
    float cover = 0.0;

    if (kind < 0.5) {
        // the beam, foot on the ground
        float height = 2.0 * glintShape.y / glintExtra.z;
        float h = q.y + 0.5 * height;
        float top = clamp(h / height, 0.0, 1.0);
        float flash = glintShape.z;
        float rise = 1.0 - top;
        float w = 0.13 + 0.10 * flash;
        float edge = 1.0 - n.x * n.x;
        glow = exp(-(q.x * q.x) / (w * w)) * edge * edge * rise * rise * (0.55 + 0.6 * flash) * (0.86 + 0.14 * sin(t * 0.19634954));
        int tx = int(floor(q.x / TEXEL));
        int ty = int(floor(h / TEXEL));
        int halfw = flash > 0.5 ? 2 : 1;
        // whole over its lower half (it has to stand out of crops and tall grass), breaking up above
        if (tx >= -halfw && tx < halfw && rise * 3.0 > dither(tx, ty) + 0.3) {
            cover = 1.0;
            colour = ((ty - int(floor(t * 0.5))) & 7) < 2 ? pale : mix(mix(tint, IVORY, 0.35), tint, top);
        }
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float ph = fract(t / 64.0 + fi * 0.3333 + seed);
            int k = int(floor(fract(seed * 7.13 + fi * 0.37) * 6.0));
            int mx = k < 3 ? k - 6 : k;
            if (tx == mx && ty == int(floor(ph * height / TEXEL)) && ph < 0.85) {
                cover = 1.0;
                colour = pale;
            }
        }
    } else if (kind < 1.5) {
        // the sparkle: its points grow and shrink in steps
        float flash = glintShape.z;
        float p = fract(t / 32.0 + seed);
        float tw = floor((1.0 - abs(2.0 * p - 1.0)) * 4.0 + 0.5) / 4.0;
        int arm = 2 + int(tw * 4.0 + 0.5) + int(flash * 2.0);
        ivec2 c = ivec2(floor(q / TEXEL + 0.5));
        int tone = starTone(c, arm, tw);
        if (tone > 0) {
            cover = 1.0;
            colour = tone == 1 ? pale : tint;
        } else if (starTone(c + ivec2(1, 0), arm, tw) + starTone(c - ivec2(1, 0), arm, tw)
                + starTone(c + ivec2(0, 1), arm, tw) + starTone(c - ivec2(0, 1), arm, tw) > 0) {
            // a line in the item's own dark tone keeps the sparkle readable on bright ground and sky
            // (deep enough to hold on ripe wheat, where boars fall)
            cover = 0.85;
            colour = tint * vec3(0.58, 0.40, 0.26);
        }
        float rad = 0.17 + 0.08 * tw + 0.10 * flash;
        float edge = max(0.0, 1.0 - dot(n, n));
        glow = exp(-dot(q, q) / (rad * rad)) * edge * edge * (0.45 + 0.35 * tw + 0.5 * flash);
    } else {
        // the landing's ring on the ground: it runs out and fades
        float u = glintShape.z;
        float radius = glintShape.x / glintExtra.z;
        float reach = radius * (1.0 - (1.0 - u) * (1.0 - u)) * 0.94;
        vec2 texel = (floor(q / TEXEL) + 0.5) * TEXEL;
        float left = 1.0 - u;
        if (abs(length(texel) - reach) < (u < 0.5 ? 1.0 : 0.5) * TEXEL) {
            cover = left * sqrt(left);
            colour = mix(pale, tint, u);
        }
        float rad = max(reach * 0.7, 0.05);
        float edge = max(0.0, 1.0 - dot(n, n));
        glow = exp(-dot(q, q) / (rad * rad)) * edge * left * left * 0.5;
    }

    float fade = glintTint.a;
    vec3 rgb = (colour * cover + tint * (glow * glintExtra.w * (1.0 - cover))) * fade;
    float alpha = cover * fade;
    if (alpha <= 0.0 && max(rgb.r, max(rgb.g, rgb.b)) < 0.004) discard;
    fragColor = vec4(rgb, alpha);
}
