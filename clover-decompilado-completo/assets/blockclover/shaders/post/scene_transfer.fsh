#version 330
uniform sampler2D Landscape;
uniform sampler2D Incoming;
layout(std140) uniform Transfer {
    vec4 fadeAndExposure;
};
in vec2 texCoord;
out vec4 fragColor;

vec3 expose(vec3 color, float exposure) {
    // The practice posts sit in complete shade in Minecraft. Lift those shadows while keeping the
    // same exposure as the storyboard on the patch of sunlit dirt in front of them.
    if (exposure > 1.) {
        float shade = 1. - smoothstep(.08, .62, max(max(color.r, color.g), color.b));
        color = mix(color, pow(color, vec3(1. / exposure)), shade * .65);
    }
    return clamp(color * exposure, 0., 1.);
}

void main() {
    float opacity = fadeAndExposure.x;
    vec3 outgoing = expose(texture(Landscape, texCoord).rgb, fadeAndExposure.y);
    if (fadeAndExposure.z != 1.) {
        // Apply each shot's exposure before mixing, including the first visible frame of a cut.
        vec3 incoming = expose(texture(Incoming, texCoord).rgb, fadeAndExposure.z);
        fragColor = vec4(mix(incoming, outgoing, opacity), 1.);
    } else {
        // Normal incoming exposure already lives in the framebuffer. Use hardware blending.
        fragColor = vec4(outgoing, opacity);
    }
}
