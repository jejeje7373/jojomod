#version 330
in vec4 tint;
in vec3 disc;
out vec4 fragColor;
void main() {
#ifdef SOFT
    // a ground light pool or the burst's glow: additive, brightest in the middle (the lab's pool shader)
    float a = clamp(1.0 - length(disc.xy), 0.0, 1.0);
    fragColor = vec4(tint.rgb * a * a * tint.a, 1.0);
#elif defined(SCREEN)
    // the impact frame: flat wedges (disc.z < 0), or the edge tint starting disc.z of the way out
    float a = tint.a;
    if (disc.z >= 0.0) a *= smoothstep(disc.z, 1.25, length(disc.xy));
    fragColor = vec4(tint.rgb, a);
#else
    fragColor = vec4(tint.rgb, 1.0);
#endif
}
