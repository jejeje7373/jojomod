#version 330
layout(std140) uniform FlankEcho {
    mat4 CastToClip;
    vec4 Clock;
};
in vec2 texCoord;
out vec4 fragColor;
float streak(vec2 q, vec2 a, vec2 b) {
    vec2 d = b - a;
    float u = dot(q - a, d) / dot(d, d);
    return u < 0. || u > 1. ? 0. : 1. - smoothstep(.28, .85, length(q - a - u * d));
}
void main() {
    float t = Clock.x;
    vec2 q = floor(texCoord * vec2(320., 180.)) + .5;
    if (Clock.y < 0.) q.x = 320. - q.x;
    float s = 12. * t;
    float a = streak(q, vec2(-5.-s,134.+s*.27), vec2(23.-s,124.+s*.27));
    a = max(a, streak(q, vec2(9.-s,139.+s*.27), vec2(21.-s,135.+s*.27)));
    a = max(a, streak(q, vec2(316.+s,56.-s*.32), vec2(294.+s,65.-s*.32)));
    a = max(a, streak(q, vec2(308.+s,51.-s*.32), vec2(300.+s,54.-s*.32)));
    float power = smoothstep(0., .20, t) * (1. - smoothstep(.63, 1., t));
    if (a * power < .02) discard;
    fragColor = vec4(.71, .64, .70, .57 * a * power);
}
