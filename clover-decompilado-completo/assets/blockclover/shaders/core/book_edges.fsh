#version 330

in vec3 radial;
in float heat;
flat in vec3 cameraAxis;
flat in float strength;
flat in int element;
out vec4 fragColor;

const vec3 RAMP[52] = vec3[](
    vec3(184,50,19), vec3(237,101,28), vec3(255,161,40), vec3(255,221,117),
    vec3(47,143,90), vec3(127,217,138), vec3(207,247,192), vec3(246,255,240),
    vec3(42,63,184), vec3(95,168,255), vec3(196,232,255), vec3(255,255,230),
    vec3(21,96,184), vec3(37,168,220), vec3(127,230,242), vec3(234,255,251),
    vec3(42,20,39), vec3(106,40,62), vec3(173,54,78), vec3(231,122,141),
    vec3(38,108,114), vec3(88,171,166), vec3(153,224,210), vec3(224,255,241),
    vec3(79,143,58), vec3(127,191,88), vec3(168,216,112), vec3(238,248,200),
    vec3(63,134,194), vec3(105,180,226), vec3(143,208,240), vec3(226,246,255),
    vec3(0), vec3(0), vec3(0), vec3(0),   // smoke has no hard accent
    vec3(63,111,174), vec3(106,159,214), vec3(143,196,236), vec3(231,244,251),
    vec3(201,128,42), vec3(242,180,55), vec3(255,224,122), vec3(255,246,216),
    vec3(100,75,50), vec3(146,104,60), vec3(183,153,110), vec3(212,189,152),
    vec3(140,90,46), vec3(228,162,44), vec3(246,200,70), vec3(255,239,174)
);
void main() {
    float facing = abs(dot(radial,cameraAxis))*inversesqrt(max(dot(radial,radial),0.00001));
    float tone = clamp(heat*(0.55+0.45*strength)+(facing-0.5)*0.32,0.0,1.0);
    int band = int(floor(tone*3.0+0.5));
    fragColor = vec4(RAMP[4*element+band]/255.0,1.0);
}
