#version 330
#moj_import <blockclover:oculus_frame.glsl>

uniform sampler2D Halo;
uniform sampler2D Aperture;
uniform sampler2D Gold;
in vec2 haloUv;
out vec4 fragColor;

void main() {
    vec4 halo = SealMode.y != 0 ? texture(Halo, haloUv) : vec4(0.0);
    // Intersect this sightline with the inlay, 1/64 of a block above the halo. This keeps the
    // gold registered on its real texels at oblique angles. The mesh depth occludes both layers.
    vec2 plane = (haloUv - 0.5) * 20.0;
    vec3 eye = -ModelView[3].xyz * mat3(ModelView);
    vec2 relief = plane + (plane - eye.xz) / max(-eye.y * 64.0, 0.00001);
    ivec2 texel = ivec2(floor(relief * 16.0 + 128.0));
    ivec2 tile = ivec2(floor(relief + 0.5));
    if (SealMode.x == 1) tile = ivec2(-tile.y, tile.x);
    if (SealMode.x == 2) tile = -tile;
    if (SealMode.x == 3) tile = ivec2(tile.y, -tile.x);
    tile += 7;
    if (all(greaterThanEqual(tile, ivec2(0))) && all(lessThan(tile, ivec2(15))) &&
            all(greaterThanEqual(texel, ivec2(0))) && all(lessThan(texel, ivec2(256)))) {
        int occupied = TileRows[tile.y / 4][tile.y % 4];
        if ((occupied & (1 << tile.x)) != 0 && texelFetch(Aperture, texel, 0).r > 0.0) {
            fragColor = vec4(mix(texture(Gold, fract(relief + 0.5)).rgb, halo.rgb, halo.a), 1.0);
            return;
        }
    }
    if (halo.a <= 0.0) discard;
    fragColor = halo;
}
