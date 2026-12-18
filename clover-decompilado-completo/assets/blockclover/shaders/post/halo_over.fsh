#version 330

// The halo composite: HALO_OVER of tools/labs/moves/js/pixel-render.js (CloverHaloRules over / rim), laid over the view
// premultiplied (one, one minus source alpha; colour only).

uniform sampler2D HaloNear;
uniform sampler2D HaloWide;
uniform sampler2D HaloCore;

layout(std140) uniform HaloOver {
    vec4 TintStrength;  // rgb tint, a strength
    vec4 RimTint;       // rgb rim tint
    vec4 RimStep;       // xy one rim width in uv (0: no rim)
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
    float core = texture(HaloCore, texCoord).r;
    float glow = 1.3 * texture(HaloNear, texCoord).r + 1.7 * texture(HaloWide, texCoord).r;
    // nothing near any marked layer (the near blur reaches past three rim widths): skip the 48 rim taps
    if (glow < 1.0 / 2048.0 && core <= 0.0) discard;
    float k = (1.0 - exp(-TintStrength.a * glow)) * (1.0 - 0.8 * core);
    fragColor = vec4(TintStrength.rgb * k, 0.7 * k);
    if (RimStep.x <= 0.0) return;
    vec3 e = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float a = 0.3926991 * float(i);
        vec2 d = vec2(cos(a), sin(a)) * RimStep.xy;
        e = max(e, vec3(texture(HaloCore, texCoord + d).r, texture(HaloCore, texCoord + 2.0 * d).r, texture(HaloCore, texCoord + 3.0 * d).r));
    }
    e = smoothstep(vec3(0.8), vec3(1.0), e);
    float r = 0.95 * max(e.x, max(0.7 * e.y, 0.4 * e.z)) * (1.0 - smoothstep(0.8, 1.0, core));
    fragColor = fragColor * (1.0 - r) + vec4(RimTint.rgb * r, r);
}
