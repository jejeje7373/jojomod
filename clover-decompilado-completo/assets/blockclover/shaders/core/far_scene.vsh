#version 330
// The far skull, Hage and their land (FarSceneRenderer): baked block tones with the game's own face shade, and how much
// of them is left through the air at their distance. The land ends at its own edges over Haze.w (Edges: west, north,
// south, east, in the mesh's space), begins over Screen.w from the ring where the player's own view ends (Screen.z) and
// ends in the air again at the end of its own view (Ground.z to Ground.w): through.x is the share of its own colour,
// through.y how much of it is there. Light.a is the share left at the foot of
// a pack's ground haze (Ground.x to Ground.y, heights in the mesh). Color.a: the face shade in 63 steps, and 64 times
// the quad's kind (0 land, 1 the skull, 2 another build).
layout(std140) uniform FarScene {
    mat4 Clip;
    vec4 Light;
    vec4 Haze;
    vec4 Eye;
    vec4 Ground;
    vec4 Screen;
    vec4 Edges;
    vec4 Fog;
    vec4 Mode;
};
in vec3 Position;
in vec4 Color;
out vec3 tone;
out vec2 through;
out float mist;
out vec3 place;
flat out float kind;
flat out int tile;
out vec2 blockUV;
void main() {
    gl_Position = Clip * vec4(Position, 1.);
    vec3 from = Position - Eye.xyz;
    // the game's own fog distance: a cylinder round the eye
    float ring = max(length(from.xz), abs(from.y));
    if (Haze.z > 0. && ring > Screen.z) {
        // Without a pack the chunks past the ring are lost in the game's fog and the far land stands in for them: its
        // depth is drawn in to just inside the ring (Haze.z of the radius at most), still in the order of its distance
        float inward = Screen.z / ring;
        vec4 near = Clip * vec4(Eye.xyz + from * inward * (1. - Haze.z * inward), 1.);
        gl_Position.z = near.z / near.w * gl_Position.w;
    }
    vec4 edge = clamp(vec4(Position.x - Edges.x, Position.z - Edges.y, Edges.z - Position.z, Edges.w - Position.x) / Haze.w, 0., 1.);
    edge = edge * edge * (3. - 2. * edge);
    float rise = smoothstep(0., 1., (ring - Screen.z) / Screen.w);
    float end = edge.x * edge.y * edge.z * edge.w * (1. - smoothstep(Ground.z, Ground.w, ring));
    float code = floor(Color.a * 255. + .5);
    kind = floor(code / 64.);
    tone = Color.rgb * (code - kind * 64.) / 63. * Light.rgb;
    float low = mix(Light.a, 1., clamp((Position.y - Ground.x) / (Ground.y - Ground.x), 0., 1.));
    // the game's own distance fog (Fog.a of its colour a block past Eye.w; none under a pack)
    mist = clamp((length(from) - Eye.w) * Fog.a, 0., 1.);
    float own = low * exp(-max(0., length(from) - Haze.x) / Haze.y);
    tile = -1;
    blockUV = vec2(0.);
    if (kind == 1.) {
        int face = int(code) - 64;
        tile = int(Color.r * 255. + .5);
        blockUV = face < 2 ? vec2(Position.z, -Position.y)
                  : face < 4 ? Position.xz : vec2(Position.x, -Position.y);
        if (face == 1 || face == 4) blockUV.x = -blockUV.x;
        // Cavity light is evaluated in the air just outside each face. Keep the eye sockets and
        // holes between the teeth dark even when the distant shader sky behind them is bright.
        float incidence = face == 3 ? 1. : face == 2 ? .48 : face < 2 ? .73 : .86;
        float skylight = .22 + .86 * sqrt(Color.g);
        float contact = .60 + .40 * smoothstep(.15, .75, Color.b);
        tone = Light.rgb * incidence * skylight * contact;
        if (Mode.x > .5) {
            // The face is backlit from the valley. Sky fills its shadows, warmer light catches
            // up-facing rims. Only the very foot disappears into the pack's ground mist.
            float shade = 1. - smoothstep(.58, 1., Color.g) * (face == 3 ? 1. : .24);
            tone *= mix(vec3(1.08, 1.13, 1.18), vec3(.96, 1.14, 1.39), shade);
            float ground = smoothstep(Ground.x - 10., Ground.x + 30., Position.y);
            own = mix(.10, 1., ground) * exp(-max(0., length(from) - Haze.x) / 1270.);
        }
    }
    // under a pack (Mode.x) the far end goes into the air by colour, whole to its last block; without one it fades
    through = Mode.x > .5 ? vec2(own * end, end > 0. ? rise : 0.) : vec2(own, rise * end);
    place = Position;
}
