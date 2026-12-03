#version 150

uniform sampler2D DiffuseSampler;
uniform float Intensity;
uniform float Time;
uniform vec3 Color;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    if (Color.r < 0.0) {
        vec2 centered = texCoord * 2.0 - 1.0;
        float dist = length(centered);
        float angle = atan(centered.y, centered.x);
        float rays = sin(angle * 36.0 + Time * 90.0) * 0.04;
        vec4 scene = texture(DiffuseSampler, texCoord);
        float luma = dot(scene.rgb, vec3(0.299, 0.587, 0.114));
        float threshold = 0.42 + rays - (1.0 - dist) * 0.08;
        float aa = max(fwidth(luma), 0.015);
        float impactBW = 1.0 - smoothstep(threshold - aa, threshold + aa, luma);
        fragColor = vec4(vec3(impactBW), 1.0);
        return;
    }

    vec2 coord = texCoord;
    coord.x += sin(texCoord.y * 14.0 + Time * 5.0) * 0.009 * Intensity;
    coord.y += cos(texCoord.x * 10.0 + Time * 4.0) * 0.005 * Intensity;

    vec4 scene = texture(DiffuseSampler, coord);
    vec4 overlay = vec4(Color, Intensity * 0.5);
    fragColor = vec4(overlay.rgb * overlay.a + scene.rgb * (1.0 - overlay.a), scene.a);
}
