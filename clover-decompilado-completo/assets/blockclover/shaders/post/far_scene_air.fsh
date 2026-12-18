#version 330
// The finished frame shrunk to a few texels (FarSceneRenderer): 16 spread taps a texel, read back with linear
// filtering as the colour of the air behind the far skull.
uniform sampler2D Scene;
in vec2 texCoord;
out vec4 fragColor;
void main() {
    vec2 cell = vec2(1. / 32., 1. / 18.);
    vec3 sum = vec3(0.);
    for (int y = 0; y < 4; y++) {
        for (int x = 0; x < 4; x++) {
            sum += texture(Scene, texCoord + (vec2(x, y) - 1.5) * .25 * cell).rgb;
        }
    }
    fragColor = vec4(sum / 16., 1.);
}
