#version 330
layout(std140) uniform Gate {
    mat4 Clip;
    vec4 Clock, Pulse, Veil, Bands, VeilColor, Glow, GlowColor;
    vec4 Palette[5];
};
flat in int kind;
flat in vec3 ink;
in vec3 local;
out vec4 fragColor;
void main() {
    if (kind == 2) {
        vec2 r = local.xz / Glow.yz;
        fragColor = vec4(GlowColor.rgb, Glow.x * exp(-dot(r,r) * 2.5));
    } else if (kind == 3) {
        float d = max(0., min(Veil.w - abs(local.x), local.y));
        float band = fract(floor(local.y * 16.) / 16. * Bands.x - Clock.x * Bands.y) < .5 ? 1. + Bands.z : 1.;
        fragColor = vec4(VeilColor.rgb, (Veil.x + Veil.y * exp(-d / Veil.z)) * band);
    } else {
        fragColor = vec4(ink, 1.);
    }
}
