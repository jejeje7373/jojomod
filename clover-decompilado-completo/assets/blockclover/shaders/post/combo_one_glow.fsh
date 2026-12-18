#version 330
uniform sampler2D InkLight;
in vec2 texCoord;
out vec4 fragColor;
void main() { fragColor = vec4(texture(InkLight,texCoord).rgb * GLOW_STRENGTH, 1.); }
