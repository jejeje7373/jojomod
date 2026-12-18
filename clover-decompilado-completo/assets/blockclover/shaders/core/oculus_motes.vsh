#version 330
#moj_import <blockclover:oculus_frame.glsl>

// Same trajectories and envelope as World Lab js/oculus-dust.js. Each screen-facing quad replaces one GL point.
uniform sampler2D Aperture;
in vec3 Origin;
in vec4 Seed;
in vec2 Corner;
out vec2 moteCorner;
flat out float opacity;
flat out float warmth;
flat out float pearl;

void main() {
    float seconds = Frame.x;
    vec2 source = Origin.xz;
    float span = fadeRange.y - 0.6;
    float speed = mix(0.34, 0.77, Seed.z) * (Seed.w < 0.55 ? -1.0 : 1.0);
    float cycle = fract(Origin.y + seconds * speed / span);
    float down = 0.6 + span * cycle;
    float phase = 6.28318 * Seed.x;
    float turn = seconds * mix(0.14, 0.32, Seed.z) + phase;
    vec2 current = vec2(sin(turn + down * 0.11), cos(turn * 0.83 + down * 0.14 + phase));
    vec2 crosswind = vec2(cos(seconds * 0.11 + down * 0.19 + phase),
                          sin(seconds * 0.15 + down * 0.08 - phase));
    source += (0.24 + 0.52 * Seed.y) * current + 0.22 * crosswind;
    float travel = down / fadeRange.x;
    vec2 width = mix(vec2(1.0), bottomScale, travel);
    vec2 axis = mix(upperLeaf, podium, travel);
    vec2 xz = axis + (source - upperLeaf) * width;

    vec4 view = ModelView * vec4(xz.x, -down, xz.y, 1.0);
    gl_Position = Projection * view;
    pearl = smoothstep(0.92, 0.975, Seed.y);
    float diameter = mix(0.036, 0.128, Seed.y * Seed.y) + 0.20 * pearl;
    float pixels = diameter * Frame.z * 0.5 * abs(Projection[1][1]) / max(1.0, -view.z);
    float spriteSize = clamp(pixels, mix(1.75, 4.0, pearl), mix(5.5, 10.0, pearl));
    gl_Position.xy += Corner * gl_Position.w * spriteSize / Frame.yz;
    moteCorner = Corner;

    vec3 masks = textureLod(Aperture, 0.5 + source / 16.0, 0.0).rgb;
    float light = mix(masks.g, masks.b, smoothstep(8.0, 30.0, down));
    float ends = smoothstep(0.6, 3.0, down) * (1.0 - smoothstep(fadeRange.x, fadeRange.y, down));
    opacity = (0.62 + 0.32 * Seed.w) * light * ends * Frame.w
            * smoothstep(0.45, 1.6, -view.z) * clamp(0.48 + pixels * 0.28, 0.5, 1.0);
    warmth = Seed.x;
}
