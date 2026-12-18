#version 330
#moj_import <blockclover:field_boundary.glsl>

// Ground tells: the attack's footprint on a 16-texel grid (combat/TellShape.distance line for line), a lit rim, a
// blended crimson body and a front that fills it as the attack comes. No noise: every tone follows the shape.

in vec2 tellAt;
flat in vec4 tellShape;
flat in vec2 tellLife;

out vec4 fragColor;

const float TEXEL = 1.0 / 16.0;
const vec3 DEEP = vec3(0.23, 0.03, 0.07);
const vec3 BODY = vec3(0.55, 0.07, 0.10);
const vec3 HOT = vec3(0.88, 0.24, 0.13);
const vec3 LIT = vec3(1.0, 0.80, 0.52);

float shapeDistance(vec2 p) {
    float len = tellShape.y;
    float rad = tellShape.z;
    if (tellShape.x < 0.5) return length(p) - rad;
    if (tellShape.x < 1.5) return length(vec2(p.x, p.y - clamp(p.y, 0.0, len))) - rad;
    float d = length(p);
    if (d < 0.001) return -0.001;
    float off = atan(abs(p.x), p.y) - tellShape.w;
    float edge = off <= 0.0 ? -d * sin(min(1.5708, -off)) : d * sin(min(1.5708, off));
    return max(edge, d - len);
}

void main() {
    if (tellShape.x > 2.5) {
        fragColor = cloverFieldBoundary(tellAt, tellShape.z, tellLife.x);
        if (fragColor.a == 0.0) discard;
        return;
    }
    vec2 p = (floor(tellAt * 16.0) + 0.5) * TEXEL;
    float d = shapeDistance(p);
    if (d > 0.0) discard;
    float span = tellShape.x < 0.5 ? tellShape.z : tellShape.x < 1.5 ? tellShape.y + 2.0 * tellShape.z : tellShape.y;
    float along = tellShape.x < 0.5 ? length(p) : tellShape.x < 1.5 ? p.y + tellShape.z : length(p);
    float front = span * tellLife.x - along;
    bool filled = front >= 0.0;
    // the body: darker to the middle, in eight steps so neighbours blend
    float depth = floor(clamp(1.0 + d / 1.4, 0.0, 1.0) * 8.0) / 8.0;
    vec3 c = filled ? mix(BODY, HOT, depth) : mix(DEEP, BODY, depth);
    float a = filled ? 0.50 + 0.22 * depth : 0.22 + 0.22 * depth;
    // the marks: a ring with ticks on a circle, chevrons that point the way along a line or cone
    bool mark = false;
    if (tellShape.x < 0.5) {
        float r = length(p);
        float ring = floor(tellShape.z * 10.0) * TEXEL;
        mark = abs(r - ring) < 0.5 * TEXEL;
        if (r > ring && r < ring + 4.0 * TEXEL) {
            float turn = atan(p.x, p.y) * 12.0 / 6.2831853;
            mark = mark || abs(fract(turn + 0.5) - 0.5) * 6.2831853 / 12.0 * r < TEXEL;
        }
    } else if (d < -4.0 * TEXEL) {
        mark = p.y > 0.25 && fract((p.y - abs(p.x) * 0.75) / 1.25) * 1.25 < 2.0 * TEXEL;
    }
    if (mark) {
        c = mix(c, filled ? LIT : HOT, 0.6);
        a = min(1.0, a + 0.25);
    }
    if (filled && front < 3.0 * TEXEL && tellLife.x < 1.0) {
        c = mix(LIT, HOT, floor(front / TEXEL) / 3.0);
        a = 0.92;
    }
    if (d > -3.0 * TEXEL) {
        c = d > -TEXEL ? HOT : d > -2.0 * TEXEL ? LIT : DEEP;
        a = d > -2.0 * TEXEL ? 0.95 : 0.75;
    }
    fragColor = vec4(c, a * tellLife.y);
}
