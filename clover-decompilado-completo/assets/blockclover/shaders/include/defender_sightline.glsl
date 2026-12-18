// The laboratory's DEFENDER_SIGHTLINE. The visible mesh and its halo coverage use the same texel cut.
float defenderSightlineKeep(vec3 eye, float dist, vec3 sightline) {
    float depth = max(0.0, -eye.z);
    float halfWidth = sightline.x * depth;
    if (sightline.z > 0.0) {
        float lateral = length(vec2(eye.x, eye.y * sightline.x / sightline.z));
        float flank = smoothstep(halfWidth, halfWidth + max(0.18, 0.45 * depth), lateral);
        float reach = mix(sightline.y, 0.42 * sightline.y, flank);
        return reach > 0.0 ? smoothstep(0.72 * reach, reach, dist) : 1.0;
    }
    float side = smoothstep(halfWidth, halfWidth + 0.18, abs(eye.x));
    float lo = max(0.0, sightline.y - 0.4);
    float distFade = sightline.y > lo ? smoothstep(lo, sightline.y, dist) : 1.0;
    return max(side, distFade);
}
