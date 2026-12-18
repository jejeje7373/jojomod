#version 330

// The halo blur: HALO_BLUR of tools/labs/moves/js/pixel-render.js, one direction of a Gaussian (13 taps at 0.4 sigma).

uniform sampler2D HaloSource;

layout(std140) uniform HaloBlur {
    vec4 BlurStep;  // xy: one sigma in uv of the full view
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
    float sum = 0.0;
    float weights = 0.0;
    for (int i = -6; i <= 6; i++) {
        float q = 0.4 * float(i);
        float w = exp(-0.5 * q * q);
        sum += w * texture(HaloSource, texCoord + BlurStep.xy * q).r;
        weights += w;
    }
    fragColor = vec4(vec3(sum / weights), 1.0);
}
