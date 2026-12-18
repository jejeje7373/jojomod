#version 330
layout(std140) uniform AntiMagicWard {
    mat4 WardToClip;
    vec4 Params;
};
in vec2 vUv;
in float vShade;
out vec4 fragColor;

// Exact lab WARD_TONES palette (#03050d, #0a0c19, #212437, #401327, #7c1530, #b81e37, #ff6465)
vec3 toneColor(int i) {
    if (i == 0) return vec3(0.012, 0.020, 0.051);
    if (i == 1) return vec3(0.039, 0.047, 0.098);
    if (i == 2) return vec3(0.129, 0.141, 0.216);
    if (i == 3) return vec3(0.251, 0.075, 0.153);
    if (i == 4) return vec3(0.486, 0.082, 0.188);
    if (i == 5) return vec3(0.722, 0.118, 0.216);
    return vec3(1.000, 0.392, 0.396);
}

void main() {
    float grow = Params.x;
    float keep = Params.y;
    float glint = Params.z;
    float beat = Params.w;
    if (vShade > 2.5) {
        // Trailing anti-magic shards (vShade == 3: obsidian ink, vShade == 4: scarlet seam)
        if (keep <= 0.02) discard;
        vec3 sc = vShade > 3.5 ? toneColor(5) : toneColor(1);
        fragColor = vec4(sc, clamp(keep * 0.95, 0.0, 1.0));
        return;
    }
    vec2 cell = floor(vUv * 16.0);
    float edge = cell.y;
    bool wisp = vShade > 1.5;
    float lick = 0.5 + 0.5 * sin(cell.x * 0.42 + beat * 0.9) * cos(cell.x * 0.17 - 0.5);
    float openCut = grow * 12.0;
    float fadeEdge = keep * 12.0 - lick * 3.8;
    if (edge > openCut || edge > fadeEdge) discard;
    if (wisp && edge > keep * 4.5 - lick * 1.6) discard;
    vec3 c = vShade < 0.5 ? toneColor(0) : (edge > 5.0 && lick > 0.65 ? toneColor(2) : toneColor(1));
    if (edge < 2.0 && !wisp) c = abs(vUv.x - glint) < 0.6 ? toneColor(6) : toneColor(5);
    else if (edge < (wisp ? 1.0 : 3.0)) c = wisp ? toneColor(4) : toneColor(3);
    fragColor = vec4(c, 1.0);
}
