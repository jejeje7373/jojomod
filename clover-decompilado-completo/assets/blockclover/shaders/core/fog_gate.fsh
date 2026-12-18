#version 330
layout(std140) uniform Fog {
    mat4 Clip;
    vec4 Eye;
    vec4 Size;
    vec4 Hit;
};
in vec3 point;
in vec2 uv;
flat in int part;
flat in float strength;
out vec4 fragColor;

// Four neighbouring values at once. The flow is continuous in time, painted in 1/16-block cells.
float noiseAt(vec2 p) {
    ivec2 i = ivec2(floor(p));
    uvec4 h = uvec4(i.x) + uvec4(0,1,0,1) + 181u * (uvec4(i.y) + uvec4(0,0,1,1));
    h = (h ^ (h >> 16u)) * 0x7feb352du;
    h = (h ^ (h >> 15u)) * 0x846ca68bu;
    vec4 v = vec4(h >> 16u) / 65535.0;
    vec2 a = fract(p);
    a = a * a * (3.0 - 2.0 * a);
    return mix(mix(v.x,v.y,a.x), mix(v.z,v.w,a.x), a.y);
}

void main() {
    float t = Eye.w;
    float fade = Hit.w * smoothstep(0.07, 0.54, distance(point, Eye.xyz));
    if (part == 4) {
        vec2 r = abs(uv - 0.5) * 2.0;
        float halo = max(0.0, 1.0 - length(r));
        float core = max(r.x, r.y) < 0.19 ? 1.0 : 0.31 * halo * halo;
        fragColor = vec4(1.0, 0.93, 0.62, strength * fade * core);
        return;
    }
    vec2 cell = floor(point.xy * 16.0);
    vec2 p = (cell + 0.5) / 16.0;
    float checker = (mod(cell.x + cell.y, 2.0) - 0.5) * 0.48;
    float wing = p.x < 0.0 ? Size.z : Size.w;
    float brim = Size.x * 0.5 - abs(p.x);
    float border = wing > 0.0 ? smoothstep(-wing, 0.05, brim) : 1.0;
    float h = Size.y;
    if (part < 0) {
        float w = abs(point.z);
        float power = part == -1 ? exp(-2.8 * w) * border : exp(-3.9 * w) * (1.0 - smoothstep(h * 0.65, h, p.y));
        fragColor = vec4(1.0, 0.775, 0.35, fade * strength * power * 0.54);
        return;
    }
    float layer = float(part);
    float rate = 0.22 + layer * 0.085;
    vec2 flow = vec2(p.x + 8.57 * layer, p.y - rate * t);
    float hem = 1.0 - smoothstep(0.0, 1.18, p.y);
    float nearWall = wing == 0.0 ? exp(-max(0.0,brim) * 3.8) : 0.0;

    // Curl the pale rising filaments around slow, broader eddies.
    float distanceToHit = length(p - Hit.xy);
    float age = Hit.z;
    float wave = distanceToHit - age * 4.8;
    float ripple = (1.0 - smoothstep(0.0, 0.72, age)) * (1.0 - smoothstep(0.0, 0.48, abs(wave)));
    vec2 q = flow;
    q.x += 0.23 * sin(1.9 * flow.y + flow.x * 1.35 + t * 0.24) + 0.14 * ripple;
    float broad = noiseAt(q * vec2(1.17, 0.86));
    vec2 curl = vec2(broad, noiseAt(q.yx * 1.05 + 15.3)) - 0.5;
    q += curl * vec2(0.94, 0.66);
    float fold = noiseAt(q * vec2(2.8, 1.22) + curl.yx * 0.65);
    float thread = 1.0 - smoothstep(0.0, 0.18, abs(fold - 0.52));
    float silk = noiseAt(q * vec2(6.5, 2.6) + vec2(fold, broad) * 1.6);
    float roll = noiseAt((flow + curl * 0.46) * vec2(1.9, 2.7));
    float base = mix(0.42 * broad + 0.35 * fold + 0.23 * silk, roll, hem * 0.82);
    float light = 0.66 * base + 0.29 * thread + 0.15 * silk + 0.23 * hem + 0.26 * nearWall;
    float veil = smoothstep(0.18, 0.83, base + 0.13 * thread);
    float crown = h - 0.19 + (broad - 0.5) * 0.93 + (silk - 0.5) * 0.39;
    float fringe = 1.0 - smoothstep(crown - 1.18, crown + 0.13, p.y);
    float alpha = (0.037 + 0.265 * veil + 0.17 * thread * silk + 0.25 * hem + 0.25 * nearWall) * fringe;
    float arc = (1.0 - smoothstep(0.04, 0.17, abs(wave))) * ripple;
    alpha += (arc * 0.48 - ripple * 0.12) * fringe;
    float shade = clamp(floor(9.0 * (light + arc * 0.8) + checker) / 8.0, 0.0, 1.0);
    vec3 tint = mix(vec3(0.78,0.49,0.155), vec3(1.0,0.86,0.51), smoothstep(0.03,0.62,shade));
    tint = mix(tint, vec3(1.0,0.995,0.925), smoothstep(0.45,0.94,shade));
    float coverage = clamp(floor(alpha * 18.0 + 0.5 + checker) / 18.0, 0.0, 1.0);
    fragColor = vec4(tint, coverage * fade * border);
}
