float dungeonHorizonFactor(vec3 position) {
    if (DungeonEye.w <= 0.0) return 0.0;
    vec3 delta = position - DungeonEye.xyz;
    float distanceToEye = max(length(delta.xz), abs(delta.y));
    return clamp((distanceToEye - Frame.w) / max(0.001, DungeonEye.w - Frame.w), 0.0, 1.0);
}
