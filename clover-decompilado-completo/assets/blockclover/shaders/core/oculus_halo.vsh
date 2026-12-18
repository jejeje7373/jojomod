#version 330
#moj_import <blockclover:oculus_frame.glsl>

out vec2 haloUv;

void main() {
    vec2 corner = OCULUS_CORNER[gl_VertexID];
    // The north-up 320-texel texture covers 20 blocks at the scale of the inlaid artwork.
    haloUv = 0.5 + 0.5 * corner;
    gl_Position = Projection * ModelView * vec4(10.0 * corner.x, 0.0, 10.0 * corner.y, 1.0);
}
