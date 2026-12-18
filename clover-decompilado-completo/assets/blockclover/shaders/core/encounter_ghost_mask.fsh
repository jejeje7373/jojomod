#version 330
// Same tone as tools/labs/fights/js/ghost-presentation.js: the look's luminance in a few steps, never its colour.
uniform sampler2D Portrait;
in vec2 texCoord;
in vec4 ghostSurface;
flat in vec3 ghostFill;
out vec4 fragColor;
void main() {
    vec4 texel = texture(Portrait, texCoord);
    if (texel.a < 0.1) discard;
    float tone = mix(ghostFill.x, 1.0, floor(pow(dot(texel.rgb, vec3(0.299, 0.587, 0.114)), ghostFill.z) * ghostFill.y + 0.5) / ghostFill.y);
    fragColor = vec4(ghostSurface.r, ghostSurface.g * tone, clamp(ghostSurface.b, 0.0, 1.0), ghostSurface.a);
}
