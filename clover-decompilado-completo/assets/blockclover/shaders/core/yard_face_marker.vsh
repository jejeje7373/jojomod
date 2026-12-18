#version 330

layout(std140) uniform YardMarker {
    vec4 Rect;
    vec4 Face;
};

out vec2 spriteTexel;

const vec2 corners[6] = vec2[6](
    vec2(0, 0), vec2(1, 0), vec2(0, 1), vec2(0, 1), vec2(1, 0), vec2(1, 1)
);

void main() {
    vec2 corner = corners[gl_VertexID];
    spriteTexel = corner * 16.0;
    gl_Position = vec4(Rect.xy + corner * Rect.zw, Face.x, 1.0);
}
