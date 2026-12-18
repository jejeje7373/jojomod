#version 330

in vec2 moteCorner;
flat in float opacity;
flat in float warmth;
flat in float pearl;
out vec4 fragColor;

void main() {
    float rr = dot(moteCorner, moteCorner);
    float grain = 1.0 - smoothstep(0.05, 1.0, rr);
    float core = exp2(-10.5 * rr);
    float aureole = exp2(-3.8 * rr) * (1.0 - smoothstep(0.58, 1.0, rr));
    float alpha = mix(grain, 0.72 * core + 0.28 * aureole, pearl) * opacity;
    if (alpha < 0.006) discard;
    vec3 gold = mix(vec3(0.98, 0.43, 0.09), vec3(1.0, 0.77, 0.35), warmth);
    gold = mix(gold, vec3(1.0, 0.88, 0.53), pearl * core);
    // The lab screen-blends display-space RGB. All authored gold channels exceed the linear sRGB toe.
    vec3 srgb = 1.055 * pow(gold, vec3(1.0 / 2.4)) - 0.055;
    fragColor = vec4(srgb * (alpha * 0.84), alpha);
}
