#version 330
uniform sampler2D Last;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    fragColor = vec4(texture(Last, texCoord).rgb, 1.);
}
