#version 330

// The move glow blur: BLUR_FRAG of tools/lab-common/js/bloom.js (5-tap separable Gaussian). A zero step is the
// downsampling copy (the weights sum to 1).

uniform sampler2D VfxSource;

layout(std140) uniform VfxBlur {
    vec4 BlurStep;  // xy: one tap step in uv (direction / source size * radius)
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec2 o1 = BlurStep.xy * 1.3846153846;
    vec2 o2 = BlurStep.xy * 3.2307692308;
    vec4 c = texture(VfxSource, texCoord) * 0.2270270270;
    c += (texture(VfxSource, texCoord + o1) + texture(VfxSource, texCoord - o1)) * 0.3162162162;
    c += (texture(VfxSource, texCoord + o2) + texture(VfxSource, texCoord - o2)) * 0.0702702703;
    fragColor = c;
}
