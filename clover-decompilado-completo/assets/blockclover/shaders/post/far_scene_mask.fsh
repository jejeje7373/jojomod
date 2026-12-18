#version 330
// Where a far-terrain mod drew its land this frame, in a few texels (FarSceneRenderer.hold): that mod's depth is
// cleared to an end of its range and never reaches one on terrain.
uniform sampler2D FarDepth;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    float far = texture(FarDepth, texCoord).r;
    fragColor = vec4(far > 1e-6 && far < .99995 ? 1. : 0.);
}
