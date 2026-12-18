#version 330
layout(std140) uniform Gate {
    mat4 Clip;
    vec4 Clock, Pulse, Veil, Bands, VeilColor, Glow, GlowColor;
    vec4 Palette[5];
};
in vec3 Position;
in vec4 GateData;
flat out int kind;
flat out vec3 ink;
out vec3 local;
void main() {
    kind = int(GateData.x);
    local = Position;
    ink = vec3(1.);
    if (kind == 0) {
        float wave = fract(GateData.z / Pulse.x - Clock.y * Pulse.y / Pulse.x + GateData.w * Pulse.w);
        int tone = int(GateData.y + (wave < Pulse.z ? 1. : 0.) + .5);
        ink = Palette[clamp(tone, 0, 4)].rgb;
    } else if (kind == 1) {
        float i = floor(GateData.w / 8.);
        float ceiling = GateData.w - 8. * i;
        float rise = fract(i * .271 + Clock.x * Clock.w / Clock.z);
        float y = rise * Clock.z;
        local = local * (y < ceiling ? min(1., (1. - rise) * 4.) : 0.) + vec3(GateData.y, y, GateData.z);
        ink = Palette[int(Bands.w)].rgb;
    }
    gl_Position = Clip * vec4(local, 1.);
}
