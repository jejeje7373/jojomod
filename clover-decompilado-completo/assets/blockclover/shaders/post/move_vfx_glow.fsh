#version 330

// The move glow composite: COMPOSITE of tools/labs/moves/js/pixel-render.js, added over the frame (RGB only).

uniform sampler2D VfxGlow0;
uniform sampler2D VfxGlow1;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    fragColor = vec4((texture(VfxGlow0, texCoord).rgb * 0.7 + texture(VfxGlow1, texCoord).rgb * 0.5) * 0.9, 1.0);
}
