#version 330

uniform sampler2D BarSampler;

in vec2 barAt;
in vec4 barTint;

out vec4 fragColor;

void main() {
    fragColor = texture(BarSampler, barAt) * barTint;
    if (fragColor.a <= 0.0) discard;
}
