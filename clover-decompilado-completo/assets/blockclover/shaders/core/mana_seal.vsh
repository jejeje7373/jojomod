#version 330
// The mana seal's meshes, in the barrier frame (+Y up, +Z out of the arena, origin on the ground).
// Part = Clock.w: 0 frame, 1 clover plate, 2 mist, 3 veil, 4 glow, 5 motes. Formulas: presentation.json sections "gate.*".
layout(std140) uniform Seal {
    mat4 Clip;      // barrier frame -> clip
    mat4 Unclip;    // screen passes only
    vec4 Cam;       // camera in the barrier frame, camera fade distance
    vec4 Clock;     // seconds, seconds stepped to the pulse, mist frame, part
    vec4 Fit;       // width, outline points, left wing, right wing
    vec4 A, B, C, D;
    vec4 Ripple;    // x, y, radius, strength
    vec4 Ring;      // ripple colour, alpha
    vec4 Tint;
    vec4 Outline[16];
};
in vec3 Position;
in vec4 Data0;
in vec4 Data1;
out vec3 at;
out vec4 info;

float archAt(float x) {   // the veil's top edge over x (authored width)
    for (int i = 1; i < int(Fit.y); i++) {
        vec2 p = Outline[i - 1].xy, q = Outline[i].xy;
        if (p.x != q.x && x <= max(p.x, q.x) && x >= min(p.x, q.x) && max(p.y, q.y) > 0.0) return p.y + (q.y - p.y) * (x - p.x) / (q.x - p.x);
    }
    return 0.0;
}

void main() {
    int part = int(Clock.w);
    float t = Clock.x, width = Fit.x;
    at = Position;
    info = Data0;
    if (part == 0) {   // A = pulse period, speed, duty, strand offset
        float wave = fract(Data0.w / A.x - Clock.y * A.y / A.x + Data1.x * A.w);
        info.z = clamp(Data0.z + (wave < A.z ? 1.0 : 0.0), 1.0, 4.0);
    } else if (part == 2) {   // A = alpha, top alpha, fade from, to; B = drift, span, margin; C = wisp seconds, from, rise, drift; D = wisp scale, alpha, frame rows
        vec3 centre;
        float size, alpha, fade = 1.0, turn = 0.0;
        if (Data1.w < 0.5) {
            float x = Data0.z - Tint.x, past = abs(x) - width / 2.0, wing = Data0.z < 0.0 ? Fit.z : Fit.w;
            float keep = past <= B.z ? 1.0 : wing > 0.0 && past <= wing ? 1.0 - past / wing : 0.0;
            float u = fract(Data1.x + t * B.x / B.y);
            centre = vec3(x, Data0.w, B.y * (0.5 - u));
            size = Data1.y * keep * smoothstep(0.0, 0.25, u) * (1.0 - smoothstep(0.75, 1.0, u));
            alpha = A.x;
            turn = Data1.z;
        } else {
            float k = Data1.x, u = fract(k * 0.618034 + t / C.x);
            centre = vec3((fract(k * 0.37 + 0.11) - 0.5) * (width - 1.0), C.y + C.z * u, 0.3 - C.w * u);
            size = D.x * smoothstep(0.0, 0.15, u) * (1.0 - u);
            alpha = D.y * (1.0 - u);
            fade = 0.0;
        }
        float c = cos(turn), s = sin(turn);
        at = centre + size * vec3(c * Position.x + s * Position.z, Position.y, c * Position.z - s * Position.x);
        info = vec4(Data0.x, Data0.y + Clock.z * D.z, alpha, fade);
    } else if (part == 3) {   // A = rise speed, offset px, sheet z, wing length
        at = vec3(Position.xy, A.z);
    } else if (part == 5) {   // A = rise, inward, height; B = hidden within, full beyond (blocks from the camera); C, D = the two mote colours
        float i = Data0.x, u = fract(fract(i * 0.271) + t * A.x / A.z), y = u * A.z;
        float x = (fract(i * 0.618034) - 0.5) * (width - 0.75);
        float third = mod(i, 3.0);
        float size = y < archAt(x * 7.0 / width) ? (1.0 + third) * min(1.0, min(u * 10.0, (1.0 - u) * 4.0)) : 0.0;
        vec3 centre = vec3(x, y, 0.5 + (fract(i * 0.37) - 0.5) - A.y * u * A.z / A.x);
        float camFade = smoothstep(B.x, B.y, distance(centre, Cam.xyz));
        size = min(size, max(0.0, (Clip * vec4(centre, 1.0)).w) * B.z) * camFade;
        at = centre + Position * size;
        info = vec4((third < 0.5 ? D.rgb : C.rgb) * Data0.y, camFade);
    }
    gl_Position = Clip * vec4(at, 1.0);
}
