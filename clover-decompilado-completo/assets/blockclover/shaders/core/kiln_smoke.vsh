#version 330

// World Lab and Minecraft share this particle clock. The two stacks breathe into the same wind.
layout(std140) uniform KilnFrame {
    mat4 ViewProj;
    vec4 West;
    vec4 East;
    vec4 Weather; // seconds, daylight, detail, camera distance
};

out vec2 local;
flat out vec4 billow;
flat out vec4 pigment;
// Separate flat varyings keep the five original lobes without an indexed stage interface on AMD.
flat out vec3 lobe0;
flat out vec3 lobe1;
flat out vec3 lobe2;
flat out vec3 lobe3;
flat out vec3 lobe4;

const vec2 CORNERS[6] = vec2[6](
    vec2(-1,-1), vec2(1,-1), vec2(1,1), vec2(-1,-1), vec2(1,1), vec2(-1,1));

vec3 smokeLobe(float roll, float k) {
    float phi = roll + k * 1.256637 + sin(k * 4.2 + roll) * 0.23;
    float r = 0.36 + 0.085 * sin(roll * 2.0 - k * 1.54);
    vec2 lobe = vec2(cos(phi), sin(phi)) * (0.46 + 0.072 * cos(roll + k));
    return vec3(lobe, r * r);
}

void main() {
    // Draw oldest first. The far pass keeps the even births, with the same ages and silhouettes.
    int card = gl_VertexID / 6;
    bool small = (card & 1) != 0;
    vec4 mouth = small ? East : West;
    float detail = Weather.z;
    int stride = detail > 0.0 ? 1 : 2;
    float time = Weather.x;
    float clock = time * 2.5 + (small ? 13.6 : 0.0);
    float birth = floor(clock / float(stride)) * float(stride) - float(40 - stride - (card / 2) * stride);
    float a = (clock - birth) / 40.0;
    float seed = mod(birth, 128.0) * 2.40528188;
    float strength = small ? 0.73 : 1.0;
    float pulse = sin(birth * 0.78539816 + (small ? 1.2 : 0.0));
    float puff = sin(seed) * 0.13 + cos(seed * 2.0) * 0.09 + 0.17 * pulse;
    float swell = smoothstep(0.0, 0.48, a);
    float air = smoothstep(0.05, 0.84, a);
    float height = strength * (27.0 * a - 6.0 * a * a + pulse * 0.93 * swell);
    float phase = time * 0.49087385 - a * 7.4;
    float gust = 0.76 * sin(phase) + 0.24 * sin(phase * 2.0 + 0.7);
    float drift = a * a * (17.5 + 3.0 * gust) + 1.8 * a;
    float curl = sin(phase * 2.0 - 5.0 * a + (small ? 1.8 : 0.0));
    vec2 wind = vec2(0.9414, 0.3372);
    vec2 crosswind = vec2(-wind.y, wind.x);
    vec2 travel = wind * (drift + (0.12 + 1.65 * a) * curl + pulse * 0.93 * air)
        + crosswind * (1.8 * a * sin(phase + 0.8) + sin(seed) * (0.08 + swell * 1.6));
    float radius = (0.70 + 3.9 * a + 0.85 * swell) * strength * (1.0 + puff * (0.44 + swell * 0.56));
    float thin = 1.0 - smoothstep(0.44, 1.0, a);
    float alpha = smoothstep(0.0, 0.024, a) * thin * (0.80 - 0.49 * air);
    bool secondary = mod(birth, 2.0) > 0.5;
    if (secondary) alpha *= detail;
    else {
        radius *= 1.0 + (1.0 - detail) * (0.16 + 0.36 * (1.0 - swell));
        alpha = mix(1.0 - (1.0 - alpha) * (1.0 - alpha), alpha, detail);
    }
    vec3 center = mouth.xyz + vec3(travel.x, height - 0.54, travel.y);
    vec3 forward = normalize(center);
    vec3 right = cross(forward, vec3(0.0, 1.0, 0.0));
    right = length(right) > 0.001 ? normalize(right) : vec3(1.0, 0.0, 0.0);
    vec3 up = cross(right, forward);
    local = CORNERS[gl_VertexID % 6];
    vec3 offset = (right * local.x + up * local.y) * radius;
    gl_Position = ViewProj * vec4(center + offset, 1.0);
    if (mouth.w == 0.0 || a >= 1.0) gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    float roll = seed + a * 4.3;
    lobe0 = smokeLobe(roll, 0.0);
    lobe1 = smokeLobe(roll, 1.0);
    lobe2 = smokeLobe(roll, 2.0);
    lobe3 = smokeLobe(roll, 3.0);
    lobe4 = smokeLobe(roll, 4.0);
    billow = vec4(radius, a, seed, detail);
    vec3 soot = mix(vec3(0.172, 0.154, 0.161), vec3(0.51, 0.494, 0.503), smoothstep(0.0, 0.48, a));
    soot = mix(soot, vec3(0.72, 0.736, 0.754), smoothstep(0.33, 0.94, a));
    pigment = vec4((soot + puff * 0.105) * (0.38 + 0.62 * Weather.y), alpha * mouth.w);
}
