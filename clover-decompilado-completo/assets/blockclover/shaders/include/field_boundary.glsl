// The outside of the gilt hem is the objective's radius. The copper arc records time lost to a breach.
vec4 cloverFieldBoundary(vec2 at, float radius, float breach) {
    vec2 p = (floor(at * 16.0) + 0.5) / 16.0;
    float r = length(p), inset = radius - r;
    if (inset < 0.0 || inset > 0.63) return vec4(0.0);
    float turn = fract(atan(p.x, -p.y) / 6.2831853 + 1.0);
    float knot = abs(fract(turn * 16.0 + 0.5) - 0.5) * 6.2831853 * r / 16.0;
    bool gilded = inset < 0.074 || abs(inset - 0.19) < 0.034 && fract(turn * 64.0) < 0.65;
    bool leaf = abs(knot + abs(inset - 0.34) - 0.20) < 0.055;
    if (!gilded && !leaf && inset > 0.14) return vec4(0.0);
    bool lost = breach > 0.0 && turn < breach;
    vec3 light = lost ? vec3(1.0, 0.47, 0.24) : vec3(0.96, 0.84, 0.48);
    vec3 shadow = lost ? vec3(0.42, 0.13, 0.10) : vec3(0.15, 0.30, 0.20);
    return vec4(gilded || leaf ? light : shadow, gilded || leaf ? 0.98 : 0.87);
}
