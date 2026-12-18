#version 330
// Local +Z points out of the fight. The four folded curtains are emitted far to near on either side.
layout(std140) uniform Fog {
    mat4 Clip;
    vec4 Eye;    // local camera, seconds
    vec4 Size;   // width, height, left and right feather on open ground
    vec4 Hit;    // local contact, age in seconds, visibility
};
out vec3 point;
out vec2 uv;
flat out int part;
flat out float strength;

const vec2 corner[6] = vec2[6](vec2(0,0),vec2(1,0),vec2(1,1),vec2(0,0),vec2(1,1),vec2(0,1));
const int COLS = 28, ROWS = 14, SHEET = COLS * ROWS;
float hash(float k) { return fract(sin(k * 12.9898) * 4375.5453); }

void main() {
    int id = gl_VertexID / 6;
    vec2 q = corner[gl_VertexID % 6];
    float t = Eye.w, h = Size.y;
    vec2 halfSpan = Size.x * 0.5 + Size.zw;
    strength = 1.0;
    uv = q;
    if (id < 3) {
        // Contact light along the floor and the inside faces of the two jambs.
        part = -1 - id;
        if (id == 0) point = vec3(mix(-halfSpan.x, halfSpan.y, q.x), 0.024, (q.y - 0.5) * 3.4);
        else {
            float side = id == 1 ? -1.0 : 1.0;
            strength = (id == 1 ? Size.z : Size.w) > 0.0 ? 0.0 : 1.0;
            point = vec3(side * (Size.x * 0.5 - 0.015), h * q.y, (q.x - 0.5) * 2.0);
        }
    } else if (id < 3 + 4 * SHEET) {
        int cell = (id - 3) % SHEET;
        int layer = (id - 3) / SHEET;
        part = Eye.z < 0.0 ? 3 - layer : layer;
        vec2 a = (vec2(cell % COLS, cell / COLS) + q) / vec2(COLS, ROWS);
        float x = mix(-halfSpan.x, halfSpan.y, a.x), y = mix(-0.28, h + 0.22, a.y);
        float k = float(part) - 1.5;
        float roll = t * 0.43 - y * 1.68 + sin(x * 2.17 + t * 0.32);
        float billow = sin(x * 2.05 + roll) * 0.110 + sin(roll * 1.37 - x * 3.12) * 0.065;
        float hem = 1.0 - smoothstep(0.0, 1.3, y);
        float z = k * (0.20 + 0.20 * hem + 0.044 * cos(roll + k)) + billow;
        float front = length(vec2(x,y) - Hit.xy) - Hit.z * 4.8;
        z += sign(k) * 0.20 * max(0.0, 1.0 - abs(front) * 1.35) * (1.0 - smoothstep(0.0, 0.72, Hit.z));
        point = vec3(x, y, z);
    } else {
        // Firefly glints move freely in front of and behind the mist.
        part = 4;
        float i = float(id - 3 - 4 * SHEET) + 1.0;
        float a = fract(hash(i) + t * (0.075 + 0.08 * hash(i + 57.0)));
        vec3 p = vec3((hash(i + 3.0) - 0.5) * Size.x + 0.28 * sin(t * 0.78 + i),
                      a * (h + 0.32), 1.06 * (hash(i + 11.0) - 0.5) + 0.36 * sin(t * 0.65 + 7.0 * i));
        vec3 n = normalize(Eye.xyz - p);
        vec3 right = normalize(cross(vec3(0,1,0), n) + vec3(0.0001,0,0));
        float r = 0.11 + 0.065 * hash(i + 77.0);
        point = p + ((q.x - 0.5) * right + (q.y - 0.5) * cross(n, right)) * r * 2.0;
        strength = smoothstep(0.0, 0.13, a) * (1.0 - smoothstep(0.65, 1.0, a))
            * (0.53 + 0.34 * sin(i + t * 2.4)) * smoothstep(0.55, 1.45, length(p - Eye.xyz));
    }
    gl_Position = Clip * vec4(point, 1);
}
