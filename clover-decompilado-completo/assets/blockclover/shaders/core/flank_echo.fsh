#version 330
layout(std140) uniform FlankEcho {
    mat4 CastToClip;
    vec4 Clock;
};
uniform sampler2D Skin;
in vec3 point;
in vec2 skinUv;
in float shade;
out vec4 fragColor;
float hash(vec3 p) {
    p = fract(p * vec3(.1031, .11369, .13787));
    p += dot(p, p.yxz + 19.19);
    return fract((p.x + p.y) * p.z);
}
void main() {
    vec4 paint = texture(Skin, skinUv);
    if (paint.a < .16) discard;
    float age = Clock.x;
    vec3 cell = floor(point * 15.99 + vec3(Clock.y + .02, .02, .02));
    float noise = .64 * hash(floor(cell / 2.)) + .36 * hash(cell);
    float wear = .10 + .98 * age * age;
    if (noise < wear) discard;
    float edge = 1. - smoothstep(wear, wear + .062, noise);
    float luma = dot(paint.rgb, vec3(.25, .57, .18));
    vec3 navy = mix(vec3(.045, .052, .095), vec3(.205, .225, .345), smoothstep(.05, .50, luma));
    vec3 silver = mix(navy, vec3(.72, .70, .74), smoothstep(.43, .88, luma));
    vec3 body = mix(silver, paint.rgb, .42 - .18 * age) * shade;
    vec3 wine = mix(vec3(.25, .055, .112), vec3(.48, .175, .245), luma);
    fragColor = vec4(mix(body, wine, edge * .68), (.955 - .11 * age) * paint.a);
}
