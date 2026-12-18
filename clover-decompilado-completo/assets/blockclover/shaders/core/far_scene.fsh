#version 330
// Mode.x: under a shader pack the far scenery is opaque and its edges dissolve plateau by plateau (8 blocks) instead
// of blending. Mode.y: a far-terrain mod's depth is in FarDepth; wherever that mod has drawn, the land and the builds
// other than the skull are left to it (the depth pass still writes them, so the land hides the skull's foot).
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
uniform sampler2D Air;
in vec3 tone;
in vec2 through;
in float mist;
in vec3 place;
flat in float kind;
#ifndef DEPTH_PASS
flat in int tile;
in vec2 blockUV;
// FarSceneRenderer binds these only on colour passes. Vulkan reflects even unused sampler declarations.
uniform sampler2D FarDepth;
uniform sampler2D SkullTiles;

// The atlas carries five independent mip sizes per tile. No filtering across material boundaries.
vec3 materialAt(int level) {
    int size = 16 >> level;
    ivec2 start = ivec2((tile % 16) * 32 + 32 - size * 2, (tile / 16) * 16);
    return texelFetch(SkullTiles, start + ivec2(fract(blockUV) * float(size)), 0).rgb;
}
#endif
out vec4 fragColor;
void main() {
    float there = through.y;
    if (Mode.x > .5) {
        // the plateau this face belongs to: half a block behind the face, away from the eye
        vec2 cell = floor((place - normalize(cross(dFdx(place), dFdy(place))) * .5).xz / 8.);
        there = step(.02 + .96 * fract(sin(dot(cell, vec2(12.9898, 78.233))) * 43758.5453), there);
    }
#ifdef DEPTH_PASS
    vec3 surface = tone;
    if (there < .5) discard;
#else
    vec3 surface = tone;
    if (kind == 1.) {
        float footprint = 16. * max(length(dFdx(blockUV)), length(dFdy(blockUV)));
        float lod = clamp(log2(max(1., footprint)), 0., 4.);
        surface *= mix(materialAt(int(floor(lod))), materialAt(int(ceil(lod))), fract(lod));
    }
    if (there <= 0.) discard;
    if (Mode.y > .5 && kind != 1.) {
        // that mod's depth is cleared to an end of its range and never reaches one on terrain
        float far = texture(FarDepth, gl_FragCoord.xy / Screen.xy).r;
        if (far > 1e-6 && far < .99995) discard;
    }
#endif
    vec3 air = texture(Air, gl_FragCoord.xy / Screen.xy).rgb;
    fragColor = vec4(mix(mix(air, surface, through.x), Fog.rgb, mist), there);
}
