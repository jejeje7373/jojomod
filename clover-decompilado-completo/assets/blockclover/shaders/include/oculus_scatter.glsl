// World Lab revision. The traced leaves, their junction and the stem feed the same volume of light.
vec4 oculusScatter(vec3 local, vec3 eyePoint, float stepDepth, float eyeToSliceY, sampler2D aperture) {
    float down = -local.y;
    if (down < 0.0 || down >= fadeRange.y || stepDepth <= 0.0) discard;
    float travel = down / fadeRange.x;
    vec2 width = mix(vec2(1.0), bottomScale, travel);
    vec2 axis = mix(upperLeaf, podium, travel);
    vec2 source = upperLeaf + (local.xz - axis) / width;
    if (max(abs(source.x), abs(source.y)) >= 8.0) discard;

    // The channels are the same Episode 1 outline at progressively softer focus.
    vec3 masks = OCULUS_SAMPLE(aperture, 0.5 + source / 16.0).rgb;
    float coverage = mix(masks.r, masks.g, smoothstep(0.0, 9.0, down));
    coverage = mix(coverage, masks.b, smoothstep(8.0, 30.0, down));
    float haze = smoothstep(1.0, 22.0, down);
    coverage += 0.35 * haze * coverage * (1.0 - coverage);
    float density = coverage * mix(0.043, 0.078, exp2(-down / 23.0)) / (width.x * width.y);

    float remaining = 1.0 - smoothstep(fadeRange.x, fadeRange.y, down);
    float stepAlongRay = stepDepth / max(-eyePoint.z, 0.05);
    float ceilingCoverage = clamp(down / max(abs(eyeToSliceY) * stepAlongRay, 0.001), 0.0, 1.0);
    float opacity = 1.0 - exp(-density * remaining * stepAlongRay * length(eyePoint) * ceilingCoverage);
    if (opacity < 0.0001) discard;
    vec3 gold = mix(vec3(1.0, 0.78, 0.44), vec3(0.99, 0.68, 0.33), smoothstep(1.0, 55.0, down));
    float ivory = smoothstep(0.24, 0.98, coverage) * mix(0.45, 0.78, exp2(-down / 28.0));
    return vec4(mix(gold, vec3(1.0, 0.94, 0.76), ivory), opacity);
}
