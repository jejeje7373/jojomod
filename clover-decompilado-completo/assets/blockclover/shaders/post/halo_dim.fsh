#version 330

// The dim screen mode (pixel-render.js SCREEN uMode 4), drawn under the effects: rgb k D, alpha 0.75 k, blended one,
// one minus source alpha (CloverHaloRules.dimAlpha). HAND: only where the first-person hand drew (its depth, reverse-Z).

#ifdef HAND
uniform sampler2D HaloDepth;
#endif

layout(std140) uniform HaloDim {
    vec4 DimColor;  // premultiplied rgb, alpha
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
#ifdef HAND
    if (texture(HaloDepth, texCoord).r <= 0.0) discard;
#endif
    fragColor = DimColor;
}
