#version 330

// The first-person arm hides the halo behind it: after the hand pass the main depth holds only the hand (cleared to 0
// before it, reverse-Z), so every texel the hand covers goes black in the coverage (the lab's overlay drawn black).

uniform sampler2D HaloDepth;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    if (texture(HaloDepth, texCoord).r <= 0.0) discard;
    fragColor = vec4(0.0, 0.0, 0.0, 1.0);
}
