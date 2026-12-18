#version 330
// The frame before over this one (FarSceneRenderer.hold), only when a far-terrain mod left its land out of this frame:
// of the mask texels it drew in the frame before (Mask, 64 x 36), over a tenth are empty in its depth now. A camera
// move loses a few in a hundred; a cut that loses more shows a frame later. Otherwise the triangle is off the screen.
uniform sampler2D FarDepth;
uniform sampler2D Mask;
out vec2 texCoord;
void main() {
    int was = 0, lost = 0;
    for (int y = 0; y < 36; y++) {
        for (int x = 0; x < 64; x++) {
            if (texelFetch(Mask, ivec2(x, y), 0).r < .5) continue;
            was++;
            float far = textureLod(FarDepth, (vec2(x, y) + .5) / vec2(64., 36.), 0.).r;
            if (far <= 1e-6 || far >= .99995) lost++;
        }
    }
    vec2 uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = was >= 8 && lost * 10 > was ? vec4(uv * 2. - 1., 0., 1.) : vec4(2., 2., 2., 1.);
    texCoord = uv;
}
