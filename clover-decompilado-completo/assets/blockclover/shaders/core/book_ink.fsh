#version 330

// Same colour and coverage as GLOW_FRAG in tools/labs/grimoire/js/book.js.
uniform sampler2D BookInk;
in vec2 texCoord;
flat in float strength;
out vec4 fragColor;

void main() {
    vec4 texel = texture(BookInk, texCoord);
    if (texel.a <= 0.0 || strength <= 0.0) discard;
    fragColor = vec4(texel.rgb, texel.a * strength);
}
